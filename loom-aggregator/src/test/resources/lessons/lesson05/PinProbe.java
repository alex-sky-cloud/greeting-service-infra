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
            Object monitor = new Object();
            ReentrantLock lock = new ReentrantLock();
            threads.add(Thread.ofVirtual().start(() -> {
                if (useMonitor) {
                    synchronized (monitor) {
                        sleepInsideLock();
                    }
                } else {
                    lock.lock();
                    try {
                        sleepInsideLock();
                    } finally {
                        lock.unlock();
                    }
                }
            }));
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
}
