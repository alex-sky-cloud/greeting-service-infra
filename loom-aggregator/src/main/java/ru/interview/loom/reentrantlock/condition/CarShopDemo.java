package ru.interview.loom.reentrantlock.condition;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * Два виртуальных потока покупают автомобили.
 * Анна ждёт Ferrari на складе.
 * Борис ждёт денег на счёте.
 * Метод buy возвращает остаток после списания.
 */
public class CarShopDemo {

    private static final long ANNA_ID = 1;

    private static final long BORIS_ID = 2;

    private static final long RESTOCK_PAUSE_MILLIS = 80;

    private static final long DEPOSIT_PAUSE_MILLIS = 80;

    private static final long BORIS_DEPOSIT = 100000;

    public static void main(String[] args) throws Exception {
        try (CarShop shop = new CarShop()) {
            ThreadFactory virtualThreads = Thread.ofVirtual().name("buyer-", 1).factory();
            try (ExecutorService executor = Executors.newThreadPerTaskExecutor(virtualThreads)) {
                Future<Long> annaRemaining = executor.submit(() -> shop.buy(ANNA_ID, "Ferrari"));
                Future<Long> borisRemaining = executor.submit(() -> shop.buy(BORIS_ID, "Jaguar"));

                Thread.sleep(RESTOCK_PAUSE_MILLIS);
                shop.restock("Ferrari", 1);

                Thread.sleep(DEPOSIT_PAUSE_MILLIS);
                shop.deposit(BORIS_ID, BORIS_DEPOSIT);

                System.out.println("Anna остаток " + annaRemaining.get());
                System.out.println("Boris остаток " + borisRemaining.get());
            }
        }
    }
}
