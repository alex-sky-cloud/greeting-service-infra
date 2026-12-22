package com.example.vtcourse.t03.demos.refunddesk;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

public class RefundDeskDemo {

    private static final long CASHBOX_WAIT_SECONDS = 2;

    private static final long TERMINAL_MILLIS = 3000;

    private static final long SECOND_CLIENT_DELAY_MILLIS = 50;

    // одна касса на весь магазин
    static final ReentrantLock cashbox = new ReentrantLock();

    static String refund(String orderId) throws InterruptedException {
        // ждать кассу не дольше 2 секунд
        if (!cashbox.tryLock(CASHBOX_WAIT_SECONDS, TimeUnit.SECONDS)) {
            return orderId + ": касса занята, возврат поставлен в очередь";
        }

        try {
            // терминал кассы проводит возврат
            Thread.sleep(TERMINAL_MILLIS);

            return orderId + ": возврат выполнен";
        } finally {
            cashbox.unlock();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        // каждый HTTP-запрос на возврат — свой виртуальный поток
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            executor.submit(() -> printRefund("order-1"));

            Thread.sleep(SECOND_CLIENT_DELAY_MILLIS);

            executor.submit(() -> printRefund("order-2"));
        }
    }

    static void printRefund(String orderId) {
        try {
            System.out.println(refund(orderId));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
