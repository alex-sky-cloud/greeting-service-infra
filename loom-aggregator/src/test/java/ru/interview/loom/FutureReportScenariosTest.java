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
 * Интеграционные тесты сборки отчёта на {@code Future} ({@code /api/report-futures}) —
 * для сравнения со structured concurrency из {@link ReportScenariosTest}.
 *
 * <p>Задержки заглушек (см. {@code application.yaml}): курс 300 мс, биржа 200 мс,
 * новости 600 / 1000 / 1800 мс.</p>
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class FutureReportScenariosTest {

    @LocalServerPort
    private int port;

    @Autowired
    private SubtaskStats stats;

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
