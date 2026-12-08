package ru.interview.loom.lessons.lesson08.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.CancelledByTimeoutException;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.CallProbe;
import ru.interview.loom.lessons.InterruptionWatch;

/**
 * Примеры к уроку 8. Тесты показывают, как StructuredTaskScope отменяет подзадачи при ошибке и по таймауту.
 */
class Lesson08CancellationExamplesTest {

    private final InterruptionWatch interruptions = new InterruptionWatch();
    private final CallProbe probe = new CallProbe(interruptions);

    @Test
    void firstFailureCancelsSiblingsAndJoinThrows() throws Exception {
        long startedAt = System.nanoTime();
        try (var scope = StructuredTaskScope.open()) {
            scope.fork(probe.sleeping("новости", Duration.ofSeconds(10)));
            scope.fork(probe.failingAfter(Duration.ofMillis(100), new IOException("биржа недоступна")));

            assertThatThrownBy(scope::join)
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(IOException.class);
        }
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        // close() дождался сородича, но он получил прерывание и не проспал десять секунд
        assertThat(elapsed).isLessThan(Duration.ofSeconds(3));
        assertThat(interruptions.awaitInterruption(Duration.ofSeconds(2))).isTrue();
    }

    @Test
    void timeoutCancelsWholeScope() throws Exception {
        try (var scope = StructuredTaskScope.open(configuration -> configuration.withTimeout(Duration.ofMillis(300)))) {
            scope.fork(probe.sleeping("медленно", Duration.ofSeconds(10)));

            assertThatThrownBy(scope::join)
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(CancelledByTimeoutException.class);
        }

        assertThat(interruptions.awaitInterruption(Duration.ofSeconds(2))).isTrue();
    }
}
