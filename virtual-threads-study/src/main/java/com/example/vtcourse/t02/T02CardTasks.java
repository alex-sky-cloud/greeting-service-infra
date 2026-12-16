package com.example.vtcourse.t02;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * Тема 02. Практика: задача 2.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/02-when-and-how-tasks.md}.
 */
public class T02CardTasks {

    private final CustomerSystems systems;

    public T02CardTasks(CustomerSystems systems) {
        this.systems = systems;
    }

    /** Задача 2. Шапка карточки клиента из трёх систем. */
    public String cardHeader(int customerId) throws Exception {

       StringBuilder result = new StringBuilder();

        ThreadFactory factory = Thread.ofVirtual().name("worker-", 1).factory();

        try(ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)){
            Future<String> headerName = executor.submit(() ->
                systems.name(customerId)
            );

            Future<Integer> headerCount = executor.submit(
                    () -> systems.orderCount(customerId)
            );

            Future<Integer> headerBonus = executor.submit(() -> systems.bonusBalance(customerId));

           return result.append(headerName.get())
                    .append(":")
                    .append(" ")
                    .append("заказов")
                    .append(" ")
                    .append(headerCount.get())
                    .append(",")
                    .append(" ")
                    .append("бонусов")
                    .append(" ")
                    .append(headerBonus.get()).toString();
        }
    }
}
