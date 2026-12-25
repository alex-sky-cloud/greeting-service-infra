package ru.interview.loom;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Main {

    public static void main(String[] args) {
        Set<Long> threadIds = ConcurrentHashMap.newKeySet();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 1_000; index++) {
                executor.submit(() -> {
                    threadIds.add(Thread.currentThread().threadId());
                    Thread.sleep(Duration.ofMillis(50));
                    return null;
                });
            }
        }

        System.out.println("разных потоков на 1000 задач: " + threadIds.size());
    }


}
