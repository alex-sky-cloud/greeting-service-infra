package ru.interview.loom.lessons.lesson03.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 3. Тест сравнивает пул фиксированного размера и виртуальные потоки.
 */
class Lesson03PoolComparisonExamplesTest {

    @Test
    void fixedPoolMakesBlockingTasksWaitInTurn() throws InterruptedException {
        Duration pause = Duration.ofMillis(100);

        Duration poolTime = measure(Executors.newFixedThreadPool(10), 100, pause);
        Duration virtualTime = measure(Executors.newVirtualThreadPerTaskExecutor(), 100, pause);

        // Пул из 10 потоков проходит сто задач десятью волнами по 100 мс
        assertThat(poolTime).isGreaterThanOrEqualTo(Duration.ofMillis(1_000));
        assertThat(virtualTime).isLessThan(poolTime);
    }

    private static Duration measure(ExecutorService executor, int taskCount, Duration pause) {
        long startedAt = System.nanoTime();
        try (executor) {
            for (int index = 0; index < taskCount; index++) {
                executor.submit(() -> {
                    Thread.sleep(pause);
                    return null;
                });
            }
        }
        return Duration.ofNanos(System.nanoTime() - startedAt);
    }
}
