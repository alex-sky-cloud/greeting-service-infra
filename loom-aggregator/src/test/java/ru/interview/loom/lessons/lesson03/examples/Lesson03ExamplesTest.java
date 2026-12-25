package ru.interview.loom.lessons.lesson03.examples;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 3. Показывают, что блокирующим задачам не нужен пул потоков.
 */
class Lesson03ExamplesTest {

    /**
     * Показывает 10 000 задач, каждая спит секунду.
     * В консоли смотрите общее время: около секунды, а не 10 000 секунд.
     */
    @Test
    void tenThousandSleepingTasksFinishInAboutOneSecond() {
        // Объявляем счётчик завершённых задач и запоминаем время старта
        AtomicInteger finished = new AtomicInteger();

        long startedAt = System.nanoTime();

        // Отправляем 10 000 задач в цикле, каждая спит секунду и увеличивает счётчик
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

            for (int index = 0; index < 10_000; index++) {
                executor.submit(() -> {
                    Thread.sleep(Duration.ofSeconds(1));

                    finished.incrementAndGet();

                    return null;
                });
            }
        }

        // Считаем затраченное время
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        // Печатаем итоги
        System.out.println("Завершено задач: " + finished.get());
        System.out.println("Общее время, мс: " + elapsed.toMillis());
        System.out.println("Последовательно это заняло бы 10 000 секунд");
    }

    /**
     * Показывает, что каждая задача получает свой virtual thread.
     * В консоли смотрите: уникальных thread id столько же, сколько задач.
     */
    @Test
    void everyTaskGetsItsOwnThread() {
        // Объявляем множество id потоков
        Set<Long> threadIds = ConcurrentHashMap.newKeySet();

        // Отправляем 1000 задач в цикле, каждая записывает id своего потока и спит 50 мс
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 1_000; index++) {
                executor.submit(() -> {
                    threadIds.add(Thread.currentThread().threadId());

                    Thread.sleep(Duration.ofMillis(50));

                    return null;
                });
            }
        }

        // Печатаем итог
        System.out.println("Отправлено задач: 1000");
        System.out.println("Уникальных thread id: " + threadIds.size());
    }
}
