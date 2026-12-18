package com.example.vtcourse.orderedpayments;

import java.util.concurrent.TimeUnit;

/**
 * Печатает строку журнала: сколько миллисекунд прошло от старта, какой поток пишет и что произошло.
 *
 * <ul>
 *     <li>по столбцу времени видно, что платежи разных клиентов идут одновременно;</li>
 *     <li>по столбцу потока видно, что платежи одного клиента выполняет один и тот же поток.</li>
 * </ul>
 */
public class TimeLog {

    private final long startNanos = System.nanoTime();

    /**
     * Печатает строку вида {@code "  57 мс  client-Иванов     Иванов: платёж 1 проведён"}.
     *
     * @param message что произошло
     */
    public void print(String message) {
        String threadName = Thread.currentThread().getName();
        System.out.printf("%5d мс  %-18s %s%n", elapsedMillis(), threadName, message);
    }

    /**
     * Возвращает время от создания журнала.
     *
     * @return прошедшее время в миллисекундах
     */
    public long elapsedMillis() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }
}
