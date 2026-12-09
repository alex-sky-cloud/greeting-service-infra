package ru.interview.loom.lessons.lesson05.examples;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Запускает 4 виртуальных потока, и каждый спит 300 мс внутри блокировки.
 * Печатает общее время в миллисекундах.
 * Программу запускают с одним потоком-носителем, поэтому закрепление хорошо видно.
 */
public class PinProbe {

    public static void main(String[] args) throws InterruptedException {
        boolean useMonitor = args[0].equals("synchronized");
        long startedAt = System.nanoTime();
        List<Thread> threads = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            // У каждого потока свой замок, поэтому потоки не конкурируют за замок
            Guard guard = useMonitor ? new MonitorGuard() : new LockGuard();
            threads.add(Thread.ofVirtual().start(() -> guard.runGuarded(PinProbe::sleepInsideLock)));
        }
        for (Thread thread : threads) {
            thread.join();
        }
        System.out.println((System.nanoTime() - startedAt) / 1_000_000);
    }

    private static void sleepInsideLock() {
        try {
            Thread.sleep(300);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Способ защитить участок кода: монитор или замок.
     */
    interface Guard {

        void runGuarded(Runnable action);
    }

    /**
     * Защита через {@code synchronized}.
     */
    static final class MonitorGuard implements Guard {

        private final Object monitor = new Object();

        @Override
        public void runGuarded(Runnable action) {
            synchronized (monitor) {
                action.run();
            }
        }
    }

    /**
     * Защита через {@code ReentrantLock}.
     */
    static final class LockGuard implements Guard {

        private final ReentrantLock lock = new ReentrantLock();

        @Override
        public void runGuarded(Runnable action) {
            lock.lock();
            try {
                action.run();
            } finally {
                lock.unlock();
            }
        }
    }
}
