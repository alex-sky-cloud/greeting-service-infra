package ru.interview.loom;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import ru.interview.loom.support.SubtaskStats;
import ru.interview.loom.support.SubtaskStats.Outcome;
import tools.jackson.databind.JsonNode;

/**
 * Приёмочные тесты практических заданий из {@code TASKS.md}.
 *
 * <p>Каждый тест выключен аннотацией {@code @Disabled("Задание N")}. Сделали задание —
 * уберите аннотацию у его теста и запустите {@code ./gradlew test --tests '*TasksAcceptanceTest*'}.
 * Тест зелёный — задание принято.</p>
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class TasksAcceptanceTest {

    @LocalServerPort
    private int port;

    @Autowired
    private SubtaskStats stats;

    /**
     * Задание 1: криптовалюта — четвёртая подзадача отчёта.
     */
    @Test
    @Disabled("Задание 1")
    void task1CryptoIsTheFourthSubtask() {
        HttpProbe.Reply ok = HttpProbe.get(port, "/api/report?crypto=BTC");
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.body().get("crypto").get("symbol").asString()).isEqualTo("BTC");
        assertThat(ok.body().get("crypto").get("priceUsd").decimalValue()).isEqualByComparingTo("97000.00");
        // Четвёртый сервис идёт параллельно: время по-прежнему равно самому медленному
        assertThat(ok.elapsedMs()).isLessThan(2_800L);

        HttpProbe.Reply failed = HttpProbe.get(port, "/api/report?crypto=BTC&fail=crypto");
        assertThat(failed.status()).isEqualTo(502);
        assertThat(failed.body().get("service").asString()).isEqualTo("crypto");
        assertThat(failed.elapsedMs()).isLessThan(1_000L);

        HttpProbe.Reply withoutCrypto = HttpProbe.get(port, "/api/report");
        assertThat(withoutCrypto.status()).isEqualTo(200);
        JsonNode crypto = withoutCrypto.body().get("crypto");
        assertThat(crypto == null || crypto.isNull()).isTrue();
    }

    /**
     * Задание 2: новости необязательны — при их сбое отчёт приходит без новостей и с предупреждением.
     */
    @Test
    @Disabled("Задание 2")
    void task2PartialReportWhenOptionalServiceFails() {
        HttpProbe.Reply partial = HttpProbe.get(port, "/api/report?fail=reuters");
        assertThat(partial.status()).isEqualTo(200);
        assertThat(partial.body().get("news")).isEmpty();
        assertThat(partial.body().get("warnings")).hasSize(1);
        assertThat(partial.body().get("warnings").get(0).asString()).contains("news");
        assertThat(partial.body().get("priceInCurrency").decimalValue()).isEqualByComparingTo("747.83");
        // Новости упали на 600 мс, ждать interfax (1800 мс) не нужно
        assertThat(partial.elapsedMs()).isLessThan(1_500L);

        HttpProbe.Reply full = HttpProbe.get(port, "/api/report");
        assertThat(full.body().get("warnings")).isEmpty();

        HttpProbe.Reply mandatoryFailed = HttpProbe.get(port, "/api/report?fail=stock");
        assertThat(mandatoryFailed.status()).isEqualTo(502);
    }

    /**
     * Задание 3: курс от самого быстрого зеркала, остальные запросы отменяются.
     */
    @Test
    @Disabled("Задание 3")
    void task3FirstSuccessfulMirrorWins() {
        long slowMirrorCancelledBefore = stats.count("currency:mirror-a", Outcome.CANCELLED);

        HttpProbe.Reply fastest = HttpProbe.get(port, "/api/rate?currency=BYN");
        assertThat(fastest.status()).isEqualTo(200);
        assertThat(fastest.body().get("source").asString()).isEqualTo("mirror-b");
        assertThat(fastest.body().get("rate").decimalValue()).isEqualByComparingTo("3.25");
        assertThat(fastest.elapsedMs()).isLessThan(700L);
        assertThat(stats.count("currency:mirror-a", Outcome.CANCELLED)).isEqualTo(slowMirrorCancelledBefore + 1);

        HttpProbe.Reply fallback = HttpProbe.get(port, "/api/rate?currency=BYN&failMirror=mirror-b");
        assertThat(fallback.status()).isEqualTo(200);
        assertThat(fallback.body().get("source").asString()).isEqualTo("mirror-c");

        HttpProbe.Reply allFailed = HttpProbe.get(port, "/api/rate?currency=BYN&failMirror=mirror-a,mirror-b,mirror-c");
        assertThat(allFailed.status()).isEqualTo(502);
        assertThat(allFailed.body().get("service").asString()).isEqualTo("currency");
    }

    /**
     * Задание 4: Semaphore защищает биржу (лимит 2 одновременных запроса) от перегрузки.
     *
     * @throws Exception если параллельные запросы не выполнились
     */
    @Test
    @Disabled("Задание 4")
    void task4SemaphoreProtectsStockExchange() throws Exception {
        List<Callable<HttpProbe.Reply>> requests = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            requests.add(() -> HttpProbe.get(port, "/api/report"));
        }
        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<HttpProbe.Reply> reply : clients.invokeAll(requests)) {
                // Без Semaphore часть запросов получает 429 от биржи и отвечает 502
                assertThat(reply.get().status()).isEqualTo(200);
            }
        }
    }

    /**
     * Задание 5: идентификатор запроса доходит до каждого внешнего вызова через ScopedValue.
     */
    @Test
    @Disabled("Задание 5")
    void task5RequestIdReachesEveryUpstreamCall() {
        String requestId = "task5-" + UUID.randomUUID();

        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report", Map.of("X-Request-Id", requestId));
        assertThat(reply.status()).isEqualTo(200);

        HttpProbe.Reply journal = HttpProbe.get(port, "/stub/journal?requestId=" + requestId);
        List<String> services = new ArrayList<>();
        journal.body().forEach(entry -> services.add(entry.get("service").asString()));
        assertThat(services).containsExactlyInAnyOrder(
                "currency:main", "stock", "news:reuters", "news:bloomberg", "news:interfax");
    }

    /**
     * Задание 6: дедлайн на новости — в отчёт попадают источники, успевшие за {@code newsDeadlineMs}.
     */
    @Test
    @Disabled("Задание 6")
    void task6NewsDeadlineKeepsOnlyFastSources() {
        long interfaxCancelledBefore = stats.count("news:interfax", Outcome.CANCELLED);

        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report?newsDeadlineMs=1300");
        assertThat(reply.status()).isEqualTo(200);
        List<String> sources = new ArrayList<>();
        reply.body().get("news").forEach(item -> sources.add(item.get("source").asString()));
        assertThat(sources).containsExactly("reuters", "bloomberg");
        assertThat(reply.body().get("warnings").get(0).asString()).contains("interfax");
        assertThat(reply.elapsedMs()).isLessThan(1_700L);
        assertThat(stats.count("news:interfax", Outcome.CANCELLED)).isEqualTo(interfaxCancelledBefore + 1);

        HttpProbe.Reply withoutDeadline = HttpProbe.get(port, "/api/report");
        assertThat(withoutDeadline.body().get("news")).hasSize(3);
    }

    /**
     * Задание 7: вариант на {@code Future} с ручной отменой при сбое — и сколько кода это стоит.
     *
     * @throws ExecutionException   не ожидается
     * @throws InterruptedException не ожидается
     */
    @Test
    @Disabled("Задание 7")
    void task7FuturesCancelOthersManually() throws ExecutionException, InterruptedException {
        long interfaxCancelledBefore = stats.count("news:interfax", Outcome.CANCELLED);

        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report-futures?fail=stock&cancelOnFailure=true");
        assertThat(reply.status()).isEqualTo(502);
        assertThat(reply.elapsedMs()).isLessThan(1_000L);
        assertThat(stats.count("news:interfax", Outcome.CANCELLED)).isEqualTo(interfaxCancelledBefore + 1);

        HttpProbe.Reply oldBehaviour = HttpProbe.get(port, "/api/report-futures?fail=stock");
        assertThat(oldBehaviour.elapsedMs()).isGreaterThanOrEqualTo(1_700L);
    }
}
