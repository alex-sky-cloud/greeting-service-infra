package ru.interview.loom.lessons.lesson08;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import ru.interview.loom.lessons.CallProbe;
import ru.interview.loom.lessons.InterruptionWatch;

/**
 * Тест задания урока 8. Пока класс {@link FailFastAggregator} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson08ExerciseTest {

    private final FailFastAggregator aggregator = new FailFastAggregator();
    private final InterruptionWatch interruptions = new InterruptionWatch();
    private final CallProbe probe = new CallProbe(interruptions);

    @Test
    void collectsResultsInCallOrder() throws Exception {
        List<String> results = aggregator.collectOrFailFast(List.of(
                probe.sleeping("курс", Duration.ofMillis(300)),
                probe.sleeping("котировка", Duration.ofMillis(100)),
                probe.sleeping("новости", Duration.ofMillis(200))));

        assertThat(results).containsExactly("курс", "котировка", "новости");
    }

    @Test
    void firstFailureInterruptsOthersAndIsReportedQuickly() throws Exception {
        long startedAt = System.nanoTime();

        assertThatThrownBy(() -> aggregator.collectOrFailFast(List.of(
                probe.sleeping("новости", Duration.ofSeconds(10)),
                probe.failingAfter(Duration.ofMillis(100), new IOException("биржа недоступна")),
                probe.sleeping("курс", Duration.ofSeconds(10)))))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(IOException.class);

        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
        assertThat(elapsed).as("ошибка должна прийти сразу, а не после медленных вызовов").isLessThan(Duration.ofSeconds(3));
        assertThat(interruptions.awaitInterruption(Duration.ofSeconds(2))).as("медленные вызовы должны получить прерывание").isTrue();
    }

    @Test
    void failureOfLastCallIsAlsoReported() {
        assertThatThrownBy(() -> aggregator.collectOrFailFast(List.of(
                probe.sleeping("курс", Duration.ofMillis(50)),
                probe.failingAfter(Duration.ofMillis(200), new IllegalStateException("сбой")))))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void emptyListGivesEmptyResult() throws Exception {
        assertThat(aggregator.collectOrFailFast(List.of())).isEmpty();
    }
}
