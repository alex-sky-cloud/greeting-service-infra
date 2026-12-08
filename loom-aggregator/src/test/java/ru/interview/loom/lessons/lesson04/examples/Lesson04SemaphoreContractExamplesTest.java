package ru.interview.loom.lessons.lesson04.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 4. Тесты показывают правила работы с разрешениями Semaphore.
 */
class Lesson04SemaphoreContractExamplesTest {

    @Test
    void releaseInFinallyReturnsPermitAfterFailure() throws InterruptedException {
        Semaphore permits = new Semaphore(1);

        Thread failing = Thread.ofVirtual().start(() -> {
            try {
                permits.acquire();
                try {
                    throw new IllegalStateException("задача упала");
                } finally {
                    permits.release();
                }
            } catch (InterruptedException | IllegalStateException expected) {
                // Исключение ожидаемо, важно только, что разрешение вернулось
            }
        });
        failing.join();

        assertThat(permits.availablePermits()).isEqualTo(1);
    }

    @Test
    void tryAcquireWithTimeoutGivesUpWhenNoPermits() throws InterruptedException {
        Semaphore permits = new Semaphore(1);
        permits.acquire();

        boolean acquired = permits.tryAcquire(100, TimeUnit.MILLISECONDS);

        assertThat(acquired).isFalse();

        permits.release();
        assertThat(permits.tryAcquire(100, TimeUnit.MILLISECONDS)).isTrue();
    }
}
