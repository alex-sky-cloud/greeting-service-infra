package ru.interview.loom.reentrantlock.condition;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Стол упаковки: очередь {@code orders} не больше {@code capacity} заказов.
 * Метод {@code put} кладёт заказ. Метод {@code take} забирает заказ.
 */
public class PackingTable {

    private final ReentrantLock lock = new ReentrantLock();

    /** Данное поле предназначено для ожидания, пока в очереди orders появится заказ. */
    private final Condition notEmpty = lock.newCondition();

    /** Данное поле предназначено для ожидания, пока в очереди orders освободится место. */
    private final Condition notFull = lock.newCondition();

    private final Deque<String> orders = new ArrayDeque<>();

    // маскимальная емкость очереди заказов - orders
    private final int capacity;

    public PackingTable(int capacity) {
        this.capacity = capacity;
    }

    /** Добавляет заказ в очередь orders. Если очередь заполнена, ждёт notFull. */
    public void put(String orderId) throws InterruptedException {
        lock.lock();
        try {
            // в orders уже capacity заказов, свободного места нет
            while (orders.size() == capacity) {
                PackingLog.log("очередь orders заполнена, " + orderId + " ждёт: вызываю notFull.await()");

                // ждём notFull: take заберёт заказ, освободит место и вызовет signal
                notFull.await();
            }

            orders.addLast(orderId);
            PackingLog.log("добавил " + orderId + " в orders, размер " + orders.size() + ": вызываю notEmpty.signal()");

            // в orders появился заказ: будим поток, который в take ждал notEmpty
            notEmpty.signal();
        } finally {
            lock.unlock();
        }
    }

    /** Забирает первый заказ из очереди orders. Если очередь пуста, ждёт notEmpty. */
    public String take() throws InterruptedException {
        lock.lock();
        try {
            // в orders нет заказов, забирать нечего
            while (orders.isEmpty()) {
                PackingLog.log("очередь orders пуста: вызываю notEmpty.await()");

                // ждём notEmpty: put положит заказ и вызовет signal
                notEmpty.await();
            }

            String orderId = orders.removeFirst();
            PackingLog.log("взял " + orderId + " из orders, размер " + orders.size() + ": вызываю notFull.signal()");

            // в orders освободилось место: будим поток, который в put ждал notFull
            notFull.signal();

            return orderId;
        } finally {
            lock.unlock();
        }
    }

    /** Сколько потоков ждут заказ в notEmpty: они вызвали await, потому что orders была пуста. */
    public int packersWaiting() {
        lock.lock();
        try {
            return lock.getWaitQueueLength(notEmpty);
        } finally {
            lock.unlock();
        }
    }
}
