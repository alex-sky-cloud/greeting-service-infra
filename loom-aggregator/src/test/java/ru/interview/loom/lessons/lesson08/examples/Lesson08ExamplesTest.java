package ru.interview.loom.lessons.lesson08.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.CancelledByTimeoutException;
import java.util.concurrent.StructuredTaskScope.Subtask;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.CallProbe;

/**
 * Примеры к уроку 8. StructuredTaskScope в Java 27 это preview API, флаг --enable-preview уже есть в build.gradle.
 */
class Lesson08ExamplesTest {

    private static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();

    private final CallProbe probe = new CallProbe();

    @Test
    void forkJoinAndGetCollectResults() throws Exception {
        try (var scope = StructuredTaskScope.open()) {
            Subtask<String> rate = scope.fork(probe.sleeping("курс", Duration.ofMillis(100)));
            Subtask<String> quote = scope.fork(probe.sleeping("котировка", Duration.ofMillis(100)));

            scope.join();

            assertThat(rate.get()).isEqualTo("курс");
            assertThat(quote.get()).isEqualTo("котировка");
        }
    }

    @Test
    void everyForkRunsInNewVirtualThread() throws Exception {
        try (var scope = StructuredTaskScope.open()) {
            Subtask<Boolean> isVirtual = scope.fork(() -> Thread.currentThread().isVirtual());

            scope.join();

            assertThat(isVirtual.get()).isTrue();
        }
    }

    @Test
    void getBeforeJoinIsForbidden() throws Exception {
        try (var scope = StructuredTaskScope.open()) {
            Subtask<String> rate = scope.fork(probe.sleeping("курс", Duration.ofMillis(100)));

            assertThatThrownBy(rate::get).isInstanceOf(IllegalStateException.class);

            scope.join();
        }
    }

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
        assertThat(probe.awaitInterruption(Duration.ofSeconds(2))).isTrue();
    }

    @Test
    void timeoutCancelsWholeScope() throws Exception {
        try (var scope = StructuredTaskScope.open(configuration -> configuration.withTimeout(Duration.ofMillis(300)))) {
            scope.fork(probe.sleeping("медленно", Duration.ofSeconds(10)));

            assertThatThrownBy(scope::join)
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(CancelledByTimeoutException.class);
        }

        assertThat(probe.awaitInterruption(Duration.ofSeconds(2))).isTrue();
    }

    @Test
    void forkedSubtasksInheritScopedValue() throws Exception {
        String seenInSubtask = ScopedValue.where(REQUEST_ID, "req-42").call(() -> {
            try (var scope = StructuredTaskScope.open()) {
                Subtask<String> subtask = scope.fork(REQUEST_ID::get);
                scope.join();
                return subtask.get();
            }
        });

        // В уроке 6 обычный дочерний поток привязку не увидел. Подзадача scope её наследует.
        assertThat(seenInSubtask).isEqualTo("req-42");
    }
}
