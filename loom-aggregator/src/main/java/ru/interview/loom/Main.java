package ru.interview.loom;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

public class Main {

    public static void main(String[] args) throws InterruptedException {

        // Оставляем в scheduler ровно один carrier thread, для этого java процесс будет запущен с опцией
        System.setProperty("jdk.virtualThreadScheduler.parallelism", "1");
        System.setProperty("jdk.virtualThreadScheduler.maxPoolSize", "1");

        long startedAt = System.nanoTime();

        // Первый virtual thread полсекунды считает на процессоре и ничего не ждёт
        Thread busyThread = Thread.ofVirtual().start(() -> {
            long busyUntil = System.nanoTime() + 500_000_000L;
            while (System.nanoTime() < busyUntil) { // цикл будет работать пока не пройдет 0.5 с (500_000_000 nanoSeconds)

            }
        });

        // Второй virtual thread печатает, сколько он ждал carrier thread
        Thread waitingThread = Thread.ofVirtual().start(() -> {
            long waitedMillis = (System.nanoTime() - startedAt) / 1_000_000;
            System.out.println("второй поток начал работу через, мс: " + waitedMillis);
        });

        busyThread.join();
        waitingThread.join();
    }
}
