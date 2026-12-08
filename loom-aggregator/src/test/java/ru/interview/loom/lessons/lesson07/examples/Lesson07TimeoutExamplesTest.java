package ru.interview.loom.lessons.lesson07.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.CallProbe;
import ru.interview.loom.lessons.InterruptionWatch;

/**
 * Примеры к уроку 7. Тесты показывают таймаут Future и отмену задач.
 */
class Lesson07TimeoutExamplesTest {

    private final InterruptionWatch interruptions = new InterruptionWatch();
    private final CallProbe probe = new CallProbe(interruptions);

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
    void getOfCompletedFutureIgnoresZeroTimeout() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> quick = executor.submit(() -> "быстро");
            Thread.sleep(100);

            // Остаток общего времени может стать нулём. Готовый результат всё равно отдаётся
            assertThat(quick.get(0, TimeUnit.MILLISECONDS)).isEqualTo("быстро");
        }
    }

    @Test
    void cancelWithInterruptStopsTask() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> slow = executor.submit(probe.sleeping("поздно", Duration.ofSeconds(10)));
            Thread.sleep(100);

            slow.cancel(true);

            assertThat(slow.isCancelled()).isTrue();
            assertThat(interruptions.awaitInterruption(Duration.ofSeconds(2))).isTrue();
        }
    }

    @Test
    void shutdownNowInterruptsEveryRunningTask() throws Exception {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        executor.submit(probe.sleeping("первый", Duration.ofSeconds(10)));
        Thread.sleep(100);

        executor.shutdownNow();

        assertThat(interruptions.awaitInterruption(Duration.ofSeconds(2))).isTrue();
        assertThat(executor.awaitTermination(2, TimeUnit.SECONDS)).isTrue();
    }
}
