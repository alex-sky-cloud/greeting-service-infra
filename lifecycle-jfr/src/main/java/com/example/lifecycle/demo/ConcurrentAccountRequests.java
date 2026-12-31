package com.example.lifecycle.demo;

import com.example.lifecycle.jfr.PrintLifecycleRecording;
import jdk.jfr.Recording;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * После старта контекста несколько клиентов одновременно читают свой счёт и его платежи.
 *
 * <ul>
 *     <li>прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаги 1–11;</li>
 *     <li>затем выполните практическое задание в этом классе: запустите приложение и читайте консоль;</li>
 *     <li>этот класс печатает отчёты и JFR по всем шагам, затем запросы клиентов на шаге 10;</li>
 *     <li>каждый клиент — виртуальный поток из метода {@code Executors.newThreadPerTaskExecutor()};</li>
 *     <li>имена потоков {@code user-1}, {@code user-2}, {@code user-3} — их видно в JFR как событие {@code jdk.VirtualThreadStart};</li>
 *     <li>клиент вызывает {@code GET /accounts/{id}} (путь {@code JdbcTemplate}) и {@code GET /accounts/{id}/payments}
 *     (путь Spring Data JPA);</li>
 *     <li>после ответов метод {@code Recording.dump()} выгружает запись, пользовательский класс {@code PrintLifecycleRecording} печатает порядок шагов;</li>
 *     <li>это единственный {@code ApplicationRunner} после старта;</li>
 *     <li>отчёты класс не перечисляет сам: контейнер передаёт все {@link StartupReport}, порядок ключей приходит из {@link StartupProperties}, то есть из {@code application.yml};</li>
 *     <li>чтобы добавить новый тип отчёта, этот класс не меняйте: константа в {@link StartupReportKey}, строка в yaml и новый класс-{@link StartupReport}.</li>
 * </ul>
 */
@Component
public class ConcurrentAccountRequests implements ApplicationRunner {

    private final ObjectProvider<WebServerApplicationContext> webServerContext;

    private final DemoProperties demoProperties;

    private final Recording recording;

    private final StartupProperties startupProperties;

    private final Map<StartupReportKey, StartupReport> reportsByKey;

    /**
     * Принимает веб-контекст, настройки демонстрации, запись JFR, список отчётов и порядок ключей.
     *
     * <ul>
     *     <li>параметр {@code startupReports} — место, где контейнер собирает реализации;</li>
     *     <li>тип элемента списка — {@link StartupReport}: контейнер ищет все bean этого типа и передаёт их списком;</li>
     *     <li>класс список не заполняет;</li>
     *     <li>порядок печати берётся из метода {@code StartupProperties.getReports()};</li>
     *     <li>это список {@link StartupReportKey} из yaml, не имена bean и не {@code @Order};</li>
     *     <li>порт Tomcat класс не читает через {@code @Value}: его отдаёт уже запущенный веб-сервер.</li>
     * </ul>
     *
     * @param webServerContext   контекст с Tomcat, если веб-сервер запущен
     * @param demoProperties     число клиентов и повтор HTTP из yaml
     * @param recordingProvider  запись из {@code main}; в тесте её может не быть
     * @param startupReports     все bean типа {@link StartupReport}
     * @param startupProperties  ключи и порядок из {@code application.yml}
     */
    public ConcurrentAccountRequests(
            ObjectProvider<WebServerApplicationContext> webServerContext,
            DemoProperties demoProperties,
            ObjectProvider<Recording> recordingProvider,
            List<StartupReport> startupReports,
            StartupProperties startupProperties) {

        this.webServerContext = webServerContext;
        this.demoProperties = demoProperties;
        this.recording = recordingProvider.getIfAvailable();
        this.startupProperties = startupProperties;

        // Spring отдаёт реализации списком, без ключа enum.
        // mapByKey раскладывает их по getKey(), чтобы печатать в порядке yaml.
        this.reportsByKey = mapByKey(startupReports);

        printCollectedReports(
                "конструктор ConcurrentAccountRequests получил List<StartupReport> от контейнера"
        );
    }

    /**
     * Печатает отчёты по ключам из yaml, запускает клиентов, печатает JFR.
     *
     * @param args аргументы командной строки, не используются
     * @throws Exception если запрос или выгрузка записи не удались
     */
    @Override
    public void run(ApplicationArguments args) throws Exception {

        printStartupReports();

        if (demoProperties.getUsers() > 0) {
            runClients();
        }

        if (recording == null) {
            return;
        }

        // stop закрыл бы запись и мешал бы слушать порт.
        // dump копирует буфер в файл, запись продолжает идти.
        Path recordingFile = recording.getDestination();

        recording.dump(recordingFile);

        try {
            PrintLifecycleRecording.print(recordingFile);
        } catch (Exception failure) {
            System.out.println("Не удалось напечатать JFR: " + failure);
            failure.printStackTrace(System.out);
        }
    }

    /**
     * Раскладывает реализации по ключу enum.
     *
     * @param startupReports все реализации, которые собрал контейнер
     * @return карта ключ → обработчик
     */
    private Map<StartupReportKey, StartupReport> mapByKey(List<StartupReport> startupReports) {

        Map<StartupReportKey, StartupReport> byKey = new EnumMap<>(StartupReportKey.class);

        for (StartupReport report : startupReports) {

            StartupReportKey key = report.getKey();
            StartupReport previous = byKey.put(key, report);

            if (previous != null) {
                throw new IllegalStateException("Два обработчика для ключа " + key);
            }
        }

        return byKey;
    }

    /**
     * Печатает, какие реализации контейнер собрал и какой порядок задал yaml.
     *
     * @param when момент: конструктор или вызов после старта
     */
    private void printCollectedReports(String when) {

        System.out.println();
        System.out.println("[startup] " + when);
        System.out.println("[startup] ключ — StartupReportKey из getKey(), не имя bean.");

        for (Map.Entry<StartupReportKey, StartupReport> entry : reportsByKey.entrySet()) {

            System.out.println("[startup] собран  key=" + entry.getKey()
                    + "  class=" + entry.getValue().getClass().getName());
        }

        for (StartupReportKey key : startupProperties.getReports()) {

            System.out.println("[startup] yaml  key=" + key);
        }
    }

    /**
     * Сначала показывает собранные реализации, затем печатает отчёты в порядке yaml.
     *
     * <ul>
     *     <li>чтобы добавить новый тип, этот метод не меняйте: константа в {@link StartupReportKey},
     *     строка в yaml и новый класс-{@link StartupReport}.</li>
     * </ul>
     */
    private void printStartupReports() {

        printCollectedReports("после старта контейнера печатаем отчёты по ключам из application.yml");

        for (StartupReportKey key : startupProperties.getReports()) {

            StartupReport report = reportsByKey.get(key);

            if (report == null) {
                throw new IllegalStateException(
                        "Нет обработчика для ключа " + key
                                + ". Контейнер собрал " + reportsByKey.keySet());
            }

            System.out.println("[startup] печатаем key=" + key);
            report.print();
        }
    }

    /**
     * Запускает виртуальные потоки клиентов и печатает ответы.
     *
     * @throws Exception если запрос не удался
     */
    private void runClients() throws Exception {

        ThreadFactory namedVirtual = Thread.ofVirtual().name("user-", 1).factory();

        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(namedVirtual)) {

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            List<Future<List<String>>> answers = new ArrayList<>();
            int users = demoProperties.getUsers();

            for (int number = 1; number <= users; number++) {

                long accountId = number;
                answers.add(executor.submit(() -> readAccountAndPayments(client, accountId)));
            }

            for (Future<List<String>> answer : answers) {

                for (String line : answer.get()) {

                    System.out.println("[demo] " + line);
                }
            }
        }
    }

    /**
     * Один клиент читает свой счёт, затем платежи этого счёта.
     *
     * @param client    HTTP-клиент
     * @param accountId номер счёта и одновременно номер клиента
     * @return две строки ответа
     * @throws Exception ошибка HTTP после нескольких попыток
     */
    private List<String> readAccountAndPayments(HttpClient client, long accountId) throws Exception {

        String account = getWithRetry(client, "/accounts/" + accountId);
        String payments = getWithRetry(client, "/accounts/" + accountId + "/payments");

        return List.of(account, payments);
    }

    /**
     * Повторяет запрос, пока Tomcat не примет соединение.
     *
     * @param client HTTP-клиент
     * @param path   путь, например {@code /accounts/1}
     * @return строка с потоком, путём, статусом и телом ответа
     * @throws Exception ошибка HTTP после нескольких попыток
     */
    private String getWithRetry(HttpClient client, String path) throws Exception {

        Exception last = null;
        int maxAttempts = demoProperties.getHttpMaxAttempts();
        Duration retryPause = demoProperties.getHttpRetryPause();

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {

            try {
                return get(client, path);
            } catch (Exception failure) {
                last = failure;
                Thread.sleep(retryPause);
            }
        }

        assert last != null;
        throw last;
    }

    /**
     * Выполняет один GET-запрос.
     *
     * @param client HTTP-клиент
     * @param path   путь
     * @return строка с потоком, путём, статусом и телом ответа
     * @throws Exception ошибка HTTP
     */
    private String get(HttpClient client, String path) throws Exception {

        int serverPort = serverPort();
        URI uri = URI.create("http://127.0.0.1:" + serverPort + path);

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        return Thread.currentThread().getName()
                + "  GET " + path
                + "  " + response.statusCode()
                + "  " + response.body();
    }

    /**
     * Фактический порт уже запущенного Tomcat.
     *
     * @return порт, который слушает веб-сервер
     */
    private int serverPort() {

        WebServerApplicationContext context = webServerContext.getIfAvailable();

        if (context == null || context.getWebServer() == null) {
            throw new IllegalStateException("Веб-сервер не запущен, порт взять негде");
        }

        return context.getWebServer().getPort();
    }
}
