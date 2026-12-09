package ru.interview.loom.lessons.lesson04.examples;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.ConcurrencyMeter;

/**
 * Примеры к уроку 4. Показывают, как Semaphore ограничивает число одновременных задач.
 */
class Lesson04ExamplesTest {

    /**
     * Показывает 50 задач без ограничения.
     * В консоли смотрите максимум одновременных задач: близко к 50.
     */
    @Test
    void withoutLimitManyTasksRunTogether() {
        // Создаём счётчик одновременных задач
        ConcurrencyMeter meter = new ConcurrencyMeter();

        // Отправляем 50 задач в цикле, каждая работает 300 мс
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 50; index++) {
                executor.submit(meter.task(Duration.ofMillis(300)));
            }
        }

        // Печатаем итоги
        System.out.println("Без ограничения: завершено задач " + meter.completed());
        System.out.println("Максимум одновременно: " + meter.maxRunning());
    }

    /**
     * Показывает Semaphore на 5 разрешений.
     * В консоли смотрите максимум одновременных задач: не больше 5.
     */
    @Test
    void semaphoreKeepsAtMostFiveTasksRunning() {
        // Создаём счётчик и Semaphore на 5 разрешений
        ConcurrencyMeter meter = new ConcurrencyMeter();

        Semaphore permits = new Semaphore(5);

        // Отправляем 50 задач в цикле: каждая берёт разрешение, работает 30 мс и возвращает разрешение
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 50; index++) {
                executor.submit(() -> {
                    permits.acquire();

                    try {
                        meter.task(Duration.ofMillis(30)).run();
                    } finally {
                        permits.release();
                    }

                    return null;
                });
            }
        }

        // Печатаем итоги
        System.out.println("Semaphore(5): завершено задач " + meter.completed());
        System.out.println("Максимум одновременно: " + meter.maxRunning());
    }

    /**
     * Показывает 1000 потоков и Semaphore на 10 разрешений.
     * В консоли смотрите: все 1000 задач завершились, одновременно работало не больше 10.
     * Остальные virtual threads ждали разрешение и не занимали OS thread.
     */
    @Test
    void thousandWaitingThreadsAreFine() {
        // Создаём счётчик и Semaphore на 10 разрешений
        ConcurrencyMeter meter = new ConcurrencyMeter();

        Semaphore permits = new Semaphore(10);

        // Отправляем 1000 задач в цикле: каждая ждёт разрешение, работает 5 мс и возвращает его
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 1_000; index++) {
                executor.submit(() -> {
                    permits.acquire();

                    try {
                        meter.task(Duration.ofMillis(5)).run();
                    } finally {
                        permits.release();
                    }

                    return null;
                });
            }
        }

        // Печатаем итоги
        System.out.println("Semaphore(10): завершено задач " + meter.completed());
        System.out.println("Максимум одновременно: " + meter.maxRunning());
    }
}
