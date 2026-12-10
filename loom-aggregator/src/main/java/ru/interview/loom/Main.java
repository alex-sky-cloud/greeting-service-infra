package ru.interview.loom;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

public class Main {

    public static void main(String[] args) {
        // один executor, в который передаём три задачи
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

        // каждая задача выполняется в своём virtual thread
        for (String service : List.of("users", "orders", "payments")) {
            executor.submit(() -> {
                // имитация вызова внешнего сервиса
                Thread.sleep(500);

                System.out.println("задача " + service + " завершена");
                return service;
            });
        }

        System.out.println("main thread: задачи отданы, вызываю close()");

        // main thread ждёт здесь, пока не завершатся все три задачи
        executor.close();

        System.out.println("main thread: close() вернул управление");
    }
}
