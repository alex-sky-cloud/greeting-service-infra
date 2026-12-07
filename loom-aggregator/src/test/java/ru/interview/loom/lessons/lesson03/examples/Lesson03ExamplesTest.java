package ru.interview.loom.lessons.lesson03.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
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
    void fixedPoolMakesBlockingTasksWaitInTurn() throws InterruptedException {
        Duration pause = Duration.ofMillis(100);

        Duration poolTime = measure(Executors.newFixedThreadPool(10), 100, pause);
        Duration virtualTime = measure(Executors.newVirtualThreadPerTaskExecutor(), 100, pause);

        // Пул из 10 потоков проходит сто задач десятью волнами по 100 мс
        assertThat(poolTime).isGreaterThanOrEqualTo(Duration.ofMillis(1_000));
        assertThat(virtualTime).isLessThan(poolTime);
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

    @Test
    void thousandConsumersWaitOnQueueWithoutPool() throws ExecutionException, InterruptedException {
        BlockingQueue<Integer> queue = new LinkedBlockingQueue<>();
        List<Future<Integer>> consumers = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 1_000; index++) {
                consumers.add(executor.submit(queue::take));
            }
            // Тысяча потоков уже ждёт в take(). Теперь кладём в очередь числа.
            for (int number = 1; number <= 1_000; number++) {
                queue.put(number);
            }
        }
        int sum = 0;
        for (Future<Integer> consumer : consumers) {
            sum += consumer.get();
        }

        assertThat(sum).isEqualTo(500_500);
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
