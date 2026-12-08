package ru.interview.loom.lessons.lesson07;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import ru.interview.loom.lessons.CallProbe;
import ru.interview.loom.lessons.InterruptionWatch;

/**
 * Тест задания урока 7. Пока класс {@link TimedAggregator} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson07ExerciseTest {

    private final TimedAggregator aggregator = new TimedAggregator();
    private final InterruptionWatch interruptions = new InterruptionWatch();
    private final CallProbe probe = new CallProbe(interruptions);

    @Test
    void collectsResultsInCallOrderAndRunsCallsInParallel() throws Exception {
        long startedAt = System.nanoTime();

        List<String> results = aggregator.collectAll(List.of(
                probe.sleeping("курс", Duration.ofMillis(300)),
                probe.sleeping("котировка", Duration.ofMillis(300)),
                probe.sleeping("новости", Duration.ofMillis(300))), Duration.ofSeconds(3));

        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
        assertThat(results).containsExactly("курс", "котировка", "новости");
        assertThat(elapsed).isLessThan(Duration.ofMillis(700));
    }

    @Test
    void throwsTimeoutAndInterruptsSlowCall() throws Exception {
        long startedAt = System.nanoTime();

        assertThatThrownBy(() -> aggregator.collectAll(List.of(
                probe.sleeping("быстро", Duration.ofMillis(50)),
                probe.sleeping("медленно", Duration.ofSeconds(10))), Duration.ofMillis(500)))
                .isInstanceOf(TimeoutException.class);

        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
        assertThat(elapsed).isLessThan(Duration.ofSeconds(3));
        assertThat(interruptions.awaitInterruption(Duration.ofSeconds(2))).as("медленный вызов должен получить прерывание").isTrue();
    }

    @Test
    void timeoutIsSharedByAllCalls() {
        // Первый вызов укладывается в таймаут, второй нет. Таймаут общий, поэтому нужен TimeoutException.
        // Если ждать каждый вызов отдельно по полному таймауту, второй вызов успеет и исключения не будет.
        assertThatThrownBy(() -> aggregator.collectAll(List.of(
                probe.sleeping("первый", Duration.ofMillis(500)),
                probe.sleeping("второй", Duration.ofMillis(1_000))), Duration.ofMillis(700)))
                .isInstanceOf(TimeoutException.class);
    }

    @Test
    void failureOfCallIsReportedAsExecutionException() {
        assertThatThrownBy(() -> aggregator.collectAll(List.of(
                probe.sleeping("курс", Duration.ofMillis(50)),
                probe.failingAfter(Duration.ofMillis(50), new IllegalStateException("биржа недоступна"))),
                Duration.ofSeconds(3)))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void emptyListGivesEmptyResult() throws Exception {
        assertThat(aggregator.collectAll(List.of(), Duration.ofSeconds(1))).isEmpty();
    }
}
