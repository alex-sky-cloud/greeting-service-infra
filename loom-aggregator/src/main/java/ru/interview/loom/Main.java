package ru.interview.loom;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

public class Main {

    public static void main(String[] args) throws InterruptedException {
        // пример 1: нумерация через name(prefix, start)
        Thread.Builder builder = Thread.ofVirtual().name("worker-", 0);

        Thread[] threads = new Thread[3];

        // три virtual thread получают worker-0, worker-1, worker-2
        for (int service = 1; service <= 3; service++) {
            int serviceNumber = service;

            threads[service - 1] = builder.start(() -> {
                try {
                    Thread.sleep(serviceNumber * 100);
                } catch (InterruptedException e) {
                    System.out.println(e.getMessage());
                }

                System.out.println(Thread.currentThread().getName() + " вызвал сервис " + serviceNumber);
            });
        }

        // ждём все три потока
        for (Thread thread : threads) {
            thread.join();
        }

        // пример 2: unstarted берёт заданное имя и передаёт его новому потоку
        Thread reportThread = Thread.ofVirtual().name("report-worker").unstarted(() -> System.out.println("выполняется в " + Thread.currentThread().getName()));

        // поток создан, но ещё не запущен, имя у него уже есть
        System.out.println("имя: " + reportThread.getName() + ", состояние: " + reportThread.getState());

        reportThread.start();
        reportThread.join();
    }
}
