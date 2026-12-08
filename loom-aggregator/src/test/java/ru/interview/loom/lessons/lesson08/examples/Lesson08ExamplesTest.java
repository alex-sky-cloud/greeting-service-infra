package ru.interview.loom.lessons.lesson08.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.CallProbe;

/**
 * Примеры к уроку 8. StructuredTaskScope в Java 27 это preview API, флаг --enable-preview уже есть в build.gradle.
 */
class Lesson08ExamplesTest {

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
}
