package ru.interview.loom;

import java.util.concurrent.atomic.AtomicBoolean;

public class Main {

    public static void main(String[] args) throws InterruptedException {
        Object monitor = new Object();
        Thread holder = Thread.ofPlatform().start(() -> {
            synchronized (monitor) { // поток `holder` захватил монитор
                try {
                    Thread.sleep(10_000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        Thread.sleep(100);

        Thread waiter = Thread.ofPlatform().start(() -> {
            synchronized (monitor) {
                System.out.println("waiter вошёл в synchronized");
            }
        });
        Thread.sleep(100);
        // Благодаря sleep(100) waiter уже запущен и ждёт monitor,
        // поэтому getState() возвращает BLOCKED.
         // join() ниже нужен, чтобы main не завершился раньше waiter
        // и его более поздний вывод тоже попал в консоль,
       // показывая порядок состояний потока waiter.
        System.out.println("waiter ждёт monitor: " + waiter.getState());

        holder.interrupt();
        holder.join();
        waiter.join();
    }
}
