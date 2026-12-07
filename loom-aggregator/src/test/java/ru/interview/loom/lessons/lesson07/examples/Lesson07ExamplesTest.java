package ru.interview.loom.lessons.lesson07.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.CallProbe;

/**
 * Примеры к уроку 7. Тесты показывают Future, таймаут и отмену.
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
    void getWithTimeoutThrowsButTaskKeepsRunning() throws Exception {
        AtomicBoolean finished = new AtomicBoolean();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> slow = executor.submit(() -> {
                Thread.sleep(500);
                finished.set(true);
                return "готово";
            });

            assertThatThrownBy(() -> slow.get(100, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            assertThat(finished).isFalse();
            // Задачу никто не отменял, она доработает сама. Это и есть утечка работы
            assertThat(slow.get()).isEqualTo("готово");
        }
        assertThat(finished).isTrue();
    }

    @Test
    void cancelWithInterruptStopsTask() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> slow = executor.submit(probe.sleeping("поздно", Duration.ofSeconds(10)));
            Thread.sleep(100);

            slow.cancel(true);

            assertThat(slow.isCancelled()).isTrue();
            assertThat(probe.awaitInterruption(Duration.ofSeconds(2))).isTrue();
        }
    }

    @Test
    void shutdownNowInterruptsEveryRunningTask() throws Exception {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        executor.submit(probe.sleeping("первый", Duration.ofSeconds(10)));
        Thread.sleep(100);

        executor.shutdownNow();

        assertThat(probe.awaitInterruption(Duration.ofSeconds(2))).isTrue();
        assertThat(executor.awaitTermination(2, TimeUnit.SECONDS)).isTrue();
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

    @Test
    void getOfCompletedFutureIgnoresZeroTimeout() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> quick = executor.submit(() -> "быстро");
            Thread.sleep(100);

            // Остаток общего времени может стать нулём. Готовый результат всё равно отдаётся
            assertThat(quick.get(0, TimeUnit.MILLISECONDS)).isEqualTo("быстро");
        }
    }
}
