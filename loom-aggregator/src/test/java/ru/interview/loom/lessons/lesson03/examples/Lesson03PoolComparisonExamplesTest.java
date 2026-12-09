package ru.interview.loom.lessons.lesson03.examples;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 3. Сравнивают пул фиксированного размера и virtual threads.
 */
class Lesson03PoolComparisonExamplesTest {

    /**
     * Показывает, что 100 блокирующих задач по 100 мс в пуле из 10 потоков идут волнами.
     * В консоли смотрите: у пула около 1000 мс, у virtual threads около 100 мс.
     */
    @Test
    void fixedPoolMakesBlockingTasksWaitInTurn() {
        // Объявляем паузу задачи и число задач
        Duration pause = Duration.ofMillis(100);

        int taskCount = 100;

        // Замеряем пул из 10 потоков
        Duration poolTime = measure(Executors.newFixedThreadPool(10), taskCount, pause);

        // Замеряем executor с virtual threads
        Duration virtualTime = measure(Executors.newVirtualThreadPerTaskExecutor(), taskCount, pause);

        // Печатаем сравнение
        System.out.println("Задач: " + taskCount + ", пауза каждой: " + pause.toMillis() + " мс");
        System.out.println("Пул из 10 потоков, мс: " + poolTime.toMillis());
        System.out.println("Virtual threads, мс: " + virtualTime.toMillis());
    }

    /**
     * Запускает задачи с паузой в заданном executor и возвращает общее время.
     */
    private static Duration measure(ExecutorService executor, int taskCount, Duration pause) {
        // Запоминаем время старта
        long startedAt = System.nanoTime();

        // Отправляем задачи в цикле, каждая спит заданную паузу, и ждём close()
        try (executor) {
            for (int index = 0; index < taskCount; index++) {
                executor.submit(() -> {
                    Thread.sleep(pause);

                    return null;
                });
            }
        }

        // Возвращаем затраченное время
        return Duration.ofNanos(System.nanoTime() - startedAt);
    }
}
