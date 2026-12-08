package ru.interview.loom.lessons.lesson05.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 5. Тесты показывают, что synchronized и ReentrantLock одинаково защищают счётчик.
 */
class Lesson05ExamplesTest {

    private long plainCounter;
    private long guardedCounter;
    private final ReentrantLock counterLock = new ReentrantLock();

    @Test
    void synchronizedKeepsCounterCorrectInVirtualThreads() throws InterruptedException {
        Object monitor = new Object();
        runInVirtualThreads(100, 1_000, () -> {
            synchronized (monitor) {
                plainCounter++;
            }
        });

        assertThat(plainCounter).isEqualTo(100_000L);
    }

    @Test
    void reentrantLockKeepsCounterCorrectInVirtualThreads() throws InterruptedException {
        runInVirtualThreads(100, 1_000, () -> {
            counterLock.lock();
            try {
                guardedCounter++;
            } finally {
                counterLock.unlock();
            }
        });

        assertThat(guardedCounter).isEqualTo(100_000L);
    }

    @Test
    void reentrantLockCanGiveUpWaiting() throws InterruptedException {
        ReentrantLock lock = new ReentrantLock();
        lock.lock();
        boolean[] acquiredByOther = new boolean[1];
        Thread other = Thread.ofVirtual().start(() -> {
            try {
                acquiredByOther[0] = lock.tryLock(100, TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        other.join();
        lock.unlock();

        // synchronized так не умеет, потому что ждёт монитор без ограничения по времени
        assertThat(acquiredByOther[0]).isFalse();
    }

    private static void runInVirtualThreads(int threadCount, int repeats, Runnable action)
            throws InterruptedException {
        List<Thread> threads = new ArrayList<>();
        for (int index = 0; index < threadCount; index++) {
            threads.add(Thread.ofVirtual().start(() -> {
                for (int repeat = 0; repeat < repeats; repeat++) {
                    action.run();
                }
            }));
        }
        for (Thread thread : threads) {
            thread.join();
        }
    }
}
