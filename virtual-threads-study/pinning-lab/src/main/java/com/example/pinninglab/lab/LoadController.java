package com.example.pinninglab.lab;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Нагрузка для задач: много одновременных запросов на печать PDF и параллельно лёгкие {@code /ping}.
 *
 * <p>Какие пути есть:
 * <ul>
 *     <li>{@code GET /lab/load/{engine}?requests=20} — печатает прямо в потоке запроса;</li>
 *     <li>{@code GET /lab/load/{engine}?requests=20&amp;mode=isolated} — печатает через {@code IsolatedPdfService};</li>
 *     <li>{@code GET /lab/carriers} — сколько carrier живо сейчас.</li>
 * </ul>
 *
 * <p>Что смотреть в ответе:
 * <ul>
 *     <li>задержка {@code /ping} показывает, свободны ли carrier: при pinning она растёт до сотен миллисекунд;</li>
 *     <li>поле {@code carriersMax} показывает, добавил ли планировщик carrier, пока шла печать.</li>
 * </ul>
 */
@RestController
public class LoadController {

    /** Сколько раз метод {@link #measurePings()} вызывает {@code /ping} за одну нагрузку. */
    private static final int PING_COUNT = 10;

    /** Пауза между двумя вызовами {@code /ping}, чтобы замерить задержку в разные моменты печати. */
    private static final Duration PING_PAUSE = Duration.ofMillis(100);

    /** Пауза перед первым {@code /ping}, чтобы запросы на печать уже успели занять carrier. */
    private static final Duration FIRST_PING_DELAY = Duration.ofMillis(50);

    /** Сколько ждать ответ одного HTTP-запроса к этому же сервису. */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);

    /** Код успешного ответа: запрос на печать или {@code /ping} прошёл. */
    private static final int HTTP_OK = 200;

    /** Как часто платформенный поток пересчитывает живые carrier. */
    private static final Duration CARRIER_SAMPLE_PAUSE = Duration.ofMillis(10);

    /** Порт этого же приложения, чтобы слать нагрузку на себя. */
    private final int serverPort;

    /** Клиент, которым нагрузка бьёт в этот же сервис. */
    private final HttpClient client = HttpClient.newHttpClient();

    /**
     * Сохраняет порт, на котором слушает этот сервис.
     *
     * @param serverPort значение {@code server.port}, в лаборатории 8091
     */
    public LoadController(@Value("${server.port}") int serverPort) {
        this.serverPort = serverPort;
    }

    /**
     * Отправляет одновременно {@code requests} запросов на печать PDF и, пока они идут, меряет задержку {@code /ping}.
     *
     * <p>Порядок:
     * <ul>
     *     <li>платформенный поток считает живые carrier, пока идёт печать;</li>
     *     <li>виртуальные потоки клиента шлют запросы на печать;</li>
     *     <li>параллельно другой виртуальный поток меряет задержку {@code /ping};</li>
     *     <li>метод ждёт все ответы и собирает {@link LoadReport}.</li>
     * </ul>
     *
     * @param engine   вариант библиотеки: {@code java}, {@code native-callback}, {@code native-blocking}, {@code sync-write}
     * @param requests сколько запросов на печать отправить одновременно
     * @param mode     {@code direct} или {@code isolated}
     * @return итог нагрузки
     * @throws Exception если ожидание ответов прервано
     */
    @GetMapping("/lab/load/{engine}")
    public LoadReport load(
            @PathVariable String engine,
            @RequestParam(defaultValue = "20") int requests,
            @RequestParam(defaultValue = "direct") String mode) throws Exception {
        String target = "isolated".equals(mode) ? "/reports/isolated/" + engine : "/reports/" + engine;

        int carriersBefore = CarrierCounter.count();
        AtomicInteger carriersMax = new AtomicInteger(carriersBefore);
        AtomicBoolean loadFinished = new AtomicBoolean();

        // Счётчик carrier — платформенный поток.
        // Виртуальный поток сам ждал бы свободный carrier и исказил бы число.
        Thread carrierSampler = Thread.ofPlatform()
                .name("carrier-sampler")
                .start(() -> sampleCarriers(carriersMax, loadFinished));

        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            long start = System.nanoTime();

            List<Future<Integer>> reports = new ArrayList<>();
            for (int number = 1; number <= requests; number++) {
                String path = target + "/order-" + number;
                reports.add(clients.submit(() -> status(path)));
            }

            Future<List<Long>> pings = clients.submit(this::measurePings);

            int failed = 0;
            for (Future<Integer> report : reports) {
                if (report.get() != HTTP_OK) {
                    failed++;
                }
            }
            long totalMillis = Duration.ofNanos(System.nanoTime() - start).toMillis();

            List<Long> pingMillis = pings.get();
            long pingMax = pingMillis.stream().mapToLong(Long::longValue).max().orElse(0);
            long pingAvg = Math.round(pingMillis.stream().mapToLong(Long::longValue).average().orElse(0));

            return new LoadReport(
                    target, requests, failed, totalMillis, pingMax, pingAvg, carriersBefore, carriersMax.get());
        } finally {
            loadFinished.set(true);
            carrierSampler.join();
        }
    }

    /**
     * Показывает, сколько carrier у планировщика виртуальных потоков сейчас и как они называются.
     *
     * @return число и имена carrier
     */
    @GetMapping("/lab/carriers")
    public Map<String, Object> carriers() {
        List<String> names = CarrierCounter.carrierNames();

        return Map.of("count", names.size(), "names", names);
    }

    /**
     * Пока идёт нагрузка, записывает наибольшее число живых carrier.
     *
     * @param carriersMax  сюда метод кладёт максимум
     * @param loadFinished флаг конца нагрузки: когда {@code true}, цикл останавливается
     */
    private void sampleCarriers(AtomicInteger carriersMax, AtomicBoolean loadFinished) {
        while (!loadFinished.get()) {
            carriersMax.accumulateAndGet(CarrierCounter.count(), Math::max);

            try {
                Thread.sleep(CARRIER_SAMPLE_PAUSE);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /**
     * Десять раз вызывает {@code /ping} и запоминает задержку каждого вызова.
     *
     * @return задержки в миллисекундах
     * @throws Exception если запрос {@code /ping} не удался
     */
    private List<Long> measurePings() throws Exception {
        Thread.sleep(FIRST_PING_DELAY);
        List<Long> latencies = new ArrayList<>();
        for (int attempt = 0; attempt < PING_COUNT; attempt++) {
            long start = System.nanoTime();
            status("/ping");
            latencies.add(Duration.ofNanos(System.nanoTime() - start).toMillis());
            Thread.sleep(PING_PAUSE);
        }
        return latencies;
    }

    /**
     * Шлёт GET на этот же сервис и возвращает HTTP-код.
     *
     * @param path путь, например {@code /ping} или {@code /reports/java/order-1}
     * @return код ответа, например 200
     * @throws Exception если запрос не удалось отправить
     */
    private int status(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + path))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
