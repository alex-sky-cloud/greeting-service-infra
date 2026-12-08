package ru.interview.loom.lessons.lesson07.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.CallProbe;

/**
 * Примеры к уроку 7. Тесты показывают Future и параллельные вызовы.
 */
class Lesson07ExamplesTest {

    private final CallProbe probe = new CallProbe();

    @Test
    void submitReturnsFutureAndGetWaitsForResult() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> rate = executor.submit(probe.sleeping("курс", Duration.ofMillis(100)));

            assertThat(rate.get()).isEqualTo("курс");
        }
    }

    @Test
    void parallelCallsTakeAsLongAsTheSlowestOne() throws Exception {
        long startedAt = System.nanoTime();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> rate = executor.submit(probe.sleeping("курс", Duration.ofMillis(300)));
            Future<String> quote = executor.submit(probe.sleeping("котировка", Duration.ofMillis(300)));
            Future<String> news = executor.submit(probe.sleeping("новости", Duration.ofMillis(300)));

            assertThat(List.of(rate.get(), quote.get(), news.get())).containsExactly("курс", "котировка", "новости");
        }
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        // Последовательно это заняло бы 900 мс
        assertThat(elapsed).isLessThan(Duration.ofMillis(700));
    }

    @Test
    void failureOfCallIsWrappedIntoExecutionException() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> broken = executor.submit(
                    probe.failingAfter(Duration.ofMillis(10), new IllegalStateException("биржа недоступна")));

            assertThatThrownBy(broken::get)
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(IllegalStateException.class)
                    .hasRootCauseMessage("биржа недоступна");
        }
    }
}
