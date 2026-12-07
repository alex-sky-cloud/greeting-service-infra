package ru.interview.loom;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import ru.interview.loom.support.SubtaskStats;
import ru.interview.loom.support.SubtaskStats.Outcome;

/**
 * Интеграционные тесты основных сценариев: приложение поднимается на случайном порту,
 * агрегатор по HTTP ходит в заглушки этого же приложения.
 *
 * <p>Задержки заглушек (см. {@code application.yaml}): курс 300 мс, биржа 200 мс,
 * новости 600 / 1000 / 1800 мс, общий таймаут 3 с.</p>
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ReportScenariosTest {

    @LocalServerPort
    private int port;

    @Autowired
    private SubtaskStats stats;

    /**
     * Успех: время ответа равно самому медленному сервису (~1,8 с), а не сумме (~3,9 с);
     * запрос обработан в виртуальном потоке.
     */
    @Test
    void successTakesAsLongAsTheSlowestService() {
        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report?ticker=AAPL&currency=BYN");

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.body().get("priceInCurrency").decimalValue()).isEqualByComparingTo("747.83");
        assertThat(reply.body().get("news")).hasSize(3);
        assertThat(reply.body().get("mode").asString()).isEqualTo("structured");
        assertThat(reply.body().get("handlerVirtual").asBoolean()).isTrue();
        assertThat(reply.elapsedMs()).isBetween(1_700L, 2_800L);
    }

    /**
     * Сбой биржи: ответ 502 приходит сразу (~0,2 с), новости и курс отменяются.
     */
    @Test
    void stockFailureCancelsOtherSubtasks() {
        long cancelledBefore = stats.count("news:interfax", Outcome.CANCELLED);

        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report?fail=stock");

        assertThat(reply.status()).isEqualTo(502);
        assertThat(reply.body().get("service").asString()).isEqualTo("stock");
        assertThat(reply.elapsedMs()).isLessThan(1_000L);
        assertThat(stats.count("news:interfax", Outcome.CANCELLED)).isEqualTo(cancelledBefore + 1);
    }

    /**
     * Таймаут: новости тормозят 6 с, scope отменяется через 3 с и отвечает 504.
     */
    @Test
    void slowServiceIsCancelledByScopeTimeout() {
        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report?slow=news");

        assertThat(reply.status()).isEqualTo(504);
        assertThat(reply.body().get("error").asString()).isEqualTo("timeout");
        assertThat(reply.elapsedMs()).isBetween(2_900L, 4_500L);
    }

    /**
     * {@code Future} + try-with-resources: та же ошибка биржи, но ответ только через ~1,8 с —
     * {@code close()} ждёт ненужные новости, и они успешно догружаются впустую.
     */
    @Test
    void futuresWaitForUselessSubtasks() {
        long newsDoneBefore = stats.count("news:interfax", Outcome.SUCCESS);

        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report-futures?fail=stock");

        assertThat(reply.status()).isEqualTo(502);
        assertThat(reply.elapsedMs()).isGreaterThanOrEqualTo(1_700L);
        assertThat(stats.count("news:interfax", Outcome.SUCCESS)).isEqualTo(newsDoneBefore + 1);
    }

    /**
     * {@code Future} без закрытия executor: ошибка уходит быстро, но новости продолжают
     * грузиться в фоне уже после ответа — утечка работы.
     *
     * @throws InterruptedException если тест прервали во время ожидания
     */
    @Test
    void futuresLeakWorkAfterResponse() throws InterruptedException {
        long newsDoneBefore = stats.count("news:interfax", Outcome.SUCCESS);

        HttpProbe.Reply reply = HttpProbe.get(port, "/api/report-futures?fail=stock&mode=leak");

        assertThat(reply.status()).isEqualTo(502);
        assertThat(reply.elapsedMs()).isLessThan(1_000L);
        // Ответ уже отправлен, а задача interfax ещё работает
        assertThat(stats.count("news:interfax", Outcome.SUCCESS)).isEqualTo(newsDoneBefore);
        Thread.sleep(Duration.ofMillis(2_000));
        assertThat(stats.count("news:interfax", Outcome.SUCCESS)).isEqualTo(newsDoneBefore + 1);
    }
}
