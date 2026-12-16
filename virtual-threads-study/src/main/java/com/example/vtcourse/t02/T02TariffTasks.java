package com.example.vtcourse.t02;

import com.example.vtcourse.common.Todo;

import java.util.*;
import java.util.concurrent.*;

/**
 * Тема 02. Практика: задача 1.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/02-when-and-how-tasks.md}.
 */
public class T02TariffTasks {

    private final TariffService tariffs;

    public T02TariffTasks(TariffService tariffs) {
        this.tariffs = tariffs;
    }

    /** Задача 1. Тарифы партнёра, не больше трёх запросов одновременно. */
    public Map<String, Integer> quotes(List<String> cities) throws Exception {

        ThreadFactory workerFactory = Thread.ofVirtual().name("worker", 1).factory();

        Map<String, Future<Integer>> futureMap = new HashMap<>();
        Map<String, Integer> result = new HashMap<>();

        try(ExecutorService executorService = Executors.newThreadPerTaskExecutor(workerFactory);){

            Semaphore semaphore = new Semaphore(3);

            for (String city : cities) {

                Future<Integer> task = executorService.submit(() -> {
                    semaphore.acquire();
                    try {
                        return tariffs.price(city);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    } finally {
                        semaphore.release();
                    }
                });

                futureMap.put(city, task);
            }

            for (String city : cities) {
                result.put(city, futureMap.get(city).get());
            }
        }

        return result;
    }
}
