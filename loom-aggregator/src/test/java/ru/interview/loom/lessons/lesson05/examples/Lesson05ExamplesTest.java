package ru.interview.loom.lessons.lesson05.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 5. Тесты показывают закрепление потока, synchronized и ReentrantLock.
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
    void synchronizedPinsOnlyBeforeJava24() throws IOException, InterruptedException {
        Duration elapsed = SingleCarrierRunner.run("synchronized");

        // Четыре потока спят по 300 мс на единственном носителе
        if (Runtime.version().feature() >= 24) {
            // JEP 491: поток отпускает носитель даже внутри synchronized, потоки спят вместе
            assertThat(elapsed).isLessThan(Duration.ofMillis(900));
        } else {
            // До Java 24 поток внутри synchronized держит носитель, потоки спят по очереди
            assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1_200));
        }
    }

    @Test
    void reentrantLockNeverPinsOnSingleCarrier() throws IOException, InterruptedException {
        Duration elapsed = SingleCarrierRunner.run("lock");

        // Так во всех версиях Java с виртуальными потоками
        assertThat(elapsed).isLessThan(Duration.ofMillis(900));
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
