package com.example.vtcourse.t01;

import com.example.vtcourse.common.Todo;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Тема 01. Практика: задачи 1–2.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/01-model-tasks.md}.
 */
public class T01DispatchTasks {

    private final SmsGateway gateway;

    public T01DispatchTasks(SmsGateway gateway) {
        this.gateway = gateway;
    }

    /** Задача 1. Рассылка SMS. */
    public int sendAll(List<String> phones) throws Exception {

        AtomicInteger count = new AtomicInteger(0);

        CopyOnWriteArrayList<Thread> threads = new CopyOnWriteArrayList<>();

        for(String phone : phones) {
            Thread start = Thread.ofVirtual().start(() -> {
                try {
                    boolean send = gateway.send(phone);
                    if (send) {
                        count.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            });

            threads.add(start);
        }

        for (Thread thread : threads) {
            thread.join();
        }

        return count.get();
    }

    /** Задача 2. Курьеры с именами. */
    public List<Thread> startCouriers(int count, Runnable route) throws InterruptedException {

        List<Thread> threads = new ArrayList<>();

        for(int i = 1; i <= count; i++) {

            Thread courier = Thread.ofVirtual().name("courier-", i)
                    .start(route);
            threads.add(courier);

        }

        for (Thread thread : threads) {
            thread.join();
        }

        return threads;
    }
}
