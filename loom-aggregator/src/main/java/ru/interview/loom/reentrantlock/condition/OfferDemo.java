package ru.interview.loom.reentrantlock.condition;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Вариант стола упаковки без ожидания. Метод offer не вызывает await:
 * если очередь orders заполнена, метод сразу возвращает false.
 */
public class OfferDemo {

    private static final int CAPACITY = 2;

    private static final int ORDERS = 3;

    private final ReentrantLock lock = new ReentrantLock();

    private final Deque<String> orders = new ArrayDeque<>();

    /** Кладёт заказ в очередь orders, только если в ней есть место. Не ждёт. */
    public boolean offer(String orderId) {
        lock.lock();
        try {
            /** Очередь orders заполнена: сразу выходим с false, поток не ждёт. */
            if (orders.size() == CAPACITY) {
                System.out.println("offer " + orderId + ": очередь orders заполнена, return false");
                return false;
            }

            orders.addLast(orderId);
            System.out.println("offer " + orderId + ": положил, в очереди orders " + orders.size() + ", return true");
            return true;
        } finally {
            /** finally выполняется после вычисления значения return, но до выхода из метода. */
            lock.unlock();
            System.out.println("offer " + orderId + ": finally выполнил unlock");
        }
    }

    public static void main(String[] args) {
        OfferDemo table = new OfferDemo();

        for (int number = 1; number <= ORDERS; number++) {
            String orderId = "order-" + number;
            boolean accepted = table.offer(orderId);
            System.out.println("main: offer вернул " + accepted + ", lock занят = " + table.lock.isLocked());
        }
    }
}
