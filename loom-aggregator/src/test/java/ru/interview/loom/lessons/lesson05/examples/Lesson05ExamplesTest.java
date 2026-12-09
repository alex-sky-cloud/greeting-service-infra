package ru.interview.loom.lessons.lesson05.examples;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 5. Показывают, что synchronized и ReentrantLock одинаково защищают счётчик.
 */
class Lesson05ExamplesTest {

    /**
     * Показывает 100 virtual threads, которые по 1000 раз увеличивают счётчик внутри synchronized.
     * В консоли смотрите итог: 100000 без потерь.
     */
    @Test
    void synchronizedKeepsCounterCorrectInVirtualThreads() throws InterruptedException {
        // Объявляем счётчик и монитор, как массив из одного элемента, чтобы менять его из лямбды
        long[] counter = new long[1];

        Object monitor = new Object();

        List<Thread> threads = new ArrayList<>();

        // Запускаем 100 потоков в цикле
        for (int index = 0; index < 100; index++) {
            threads.add(Thread.ofVirtual().start(() -> {
                // Каждый поток увеличивает счётчик 1000 раз внутри synchronized
                for (int repeat = 0; repeat < 1_000; repeat++) {
                    synchronized (monitor) {
                        counter[0]++;
                    }
                }
            }));
        }

        // Ждём каждый поток в цикле
        for (Thread thread : threads) {
            thread.join();
        }

        // Печатаем итог
        System.out.println("synchronized: ожидали 100000, получили " + counter[0]);
    }

    /**
     * Показывает ту же работу с ReentrantLock.
     * В консоли смотрите итог: 100000 без потерь.
     */
    @Test
    void reentrantLockKeepsCounterCorrectInVirtualThreads() throws InterruptedException {
        // Объявляем счётчик, замок и список потоков
        long[] counter = new long[1];

        ReentrantLock lock = new ReentrantLock();

        List<Thread> threads = new ArrayList<>();

        // Запускаем 100 потоков в цикле
        for (int index = 0; index < 100; index++) {
            threads.add(Thread.ofVirtual().start(() -> {
                // Каждый поток увеличивает счётчик 1000 раз внутри lock/unlock
                for (int repeat = 0; repeat < 1_000; repeat++) {
                    lock.lock();

                    try {
                        counter[0]++;
                    } finally {
                        lock.unlock();
                    }
                }
            }));
        }

        // Ждём каждый поток в цикле
        for (Thread thread : threads) {
            thread.join();
        }

        // Печатаем итог
        System.out.println("ReentrantLock: ожидали 100000, получили " + counter[0]);
    }

    /**
     * Показывает, что ReentrantLock умеет отказаться от ожидания через tryLock с таймаутом.
     * В консоли смотрите результат tryLock: false, потому что замок держит основной поток.
     * synchronized так не умеет, он ждёт монитор без ограничения по времени.
     */
    @Test
    void reentrantLockCanGiveUpWaiting() throws InterruptedException {
        // Создаём замок и занимаем его в основном потоке
        ReentrantLock lock = new ReentrantLock();

        lock.lock();

        // Объявляем место для результата другого потока
        boolean[] acquiredByOther = new boolean[1];

        // Запускаем поток, который ждёт замок не дольше 100 мс
        Thread other = Thread.ofVirtual().start(() -> {
            try {
                acquiredByOther[0] = lock.tryLock(100, TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });

        // Ждём завершения другого потока и освобождаем замок
        other.join();

        lock.unlock();

        // Печатаем результат
        System.out.println("tryLock(100 мс) в другом потоке вернул: " + acquiredByOther[0]);
    }
}
