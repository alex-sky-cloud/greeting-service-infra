package ru.interview.loom.lessons.lesson04.examples;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 4. Показывают правила работы с разрешениями Semaphore.
 */
class Lesson04SemaphoreContractExamplesTest {

    /**
     * Показывает, что release() в finally возвращает разрешение, даже если задача упала.
     * В консоли смотрите число свободных разрешений после падения: 1.
     */
    @Test
    void releaseInFinallyReturnsPermitAfterFailure() throws InterruptedException {
        // Создаём Semaphore на одно разрешение
        Semaphore permits = new Semaphore(1);

        // Запускаем поток, который берёт разрешение и падает внутри try
        Thread failing = Thread.ofVirtual().start(() -> {
            try {
                permits.acquire();

                try {
                    throw new IllegalStateException("задача упала");
                } finally {
                    permits.release();
                }
            } catch (InterruptedException | IllegalStateException expected) {
                System.out.println("Поймали: " + expected.getMessage());
            }
        });

        // Ждём завершения потока
        failing.join();

        // Печатаем число свободных разрешений
        System.out.println("Свободных разрешений после падения: " + permits.availablePermits());
    }

    /**
     * Показывает tryAcquire с таймаутом.
     * В консоли смотрите: первый tryAcquire вернул false, после release() второй вернул true.
     */
    @Test
    void tryAcquireWithTimeoutGivesUpWhenNoPermits() throws InterruptedException {
        // Создаём Semaphore на одно разрешение и забираем его
        Semaphore permits = new Semaphore(1);

        permits.acquire();

        // Пробуем взять ещё одно разрешение и ждём 100 мс
        boolean acquired = permits.tryAcquire(100, TimeUnit.MILLISECONDS);

        System.out.println("tryAcquire, когда разрешений нет: " + acquired);

        // Возвращаем разрешение и пробуем снова
        permits.release();

        boolean acquiredAgain = permits.tryAcquire(100, TimeUnit.MILLISECONDS);

        System.out.println("tryAcquire после release(): " + acquiredAgain);
    }
}
