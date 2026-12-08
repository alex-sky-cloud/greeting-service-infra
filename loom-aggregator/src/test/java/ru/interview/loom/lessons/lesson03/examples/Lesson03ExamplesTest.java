package ru.interview.loom.lessons.lesson03.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 3. Тесты показывают, что блокирующие задачи не требуют пула потоков.
 */
class Lesson03ExamplesTest {

    @Test
    void tenThousandSleepingTasksFinishInAboutOneSecond() {
        AtomicInteger finished = new AtomicInteger();
        long startedAt = System.nanoTime();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 10_000; index++) {
                executor.submit(() -> {
                    Thread.sleep(Duration.ofSeconds(1));
                    finished.incrementAndGet();
                    return null;
                });
            }
        }
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        assertThat(finished.get()).isEqualTo(10_000);
        // Последовательно это заняло бы почти три часа. Запас до 8 секунд защищает от медленной машины.
        assertThat(elapsed).isLessThan(Duration.ofSeconds(8));
    }

    @Test
    void everyTaskGetsItsOwnThread() throws InterruptedException {
        Set<Long> threadIds = ConcurrentHashMap.newKeySet();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 1_000; index++) {
                executor.submit(() -> {
                    threadIds.add(Thread.currentThread().threadId());
                    Thread.sleep(Duration.ofMillis(50));
                    return null;
                });
            }
        }

        assertThat(threadIds).hasSize(1_000);
    }
}
