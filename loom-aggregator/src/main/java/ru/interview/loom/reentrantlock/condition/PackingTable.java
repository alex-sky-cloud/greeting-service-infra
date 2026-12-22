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

    /** Данное поле — очередь потоков, которые ждут появления заказа в очереди orders. */
    private final Condition orderWaitQueue = lock.newCondition();

    /** Данное поле — очередь потоков, которые ждут свободное место в очереди orders. */
    private final Condition spaceWaitQueue = lock.newCondition();

    private final Deque<String> orders = new ArrayDeque<>();

    /** Наибольшее число заказов, которое может лежать в очереди orders. */
    private final int capacity;

    public PackingTable(int capacity) {
        this.capacity = capacity;
    }

    /** Добавляет заказ в очередь orders. Если очередь заполнена, поток ждёт в очереди объекта из поля spaceWaitQueue. */
    public void put(String orderId) throws InterruptedException {
        lock.lock();
        try {
            /**
             * Цикл проверяет, заполнена ли очередь orders до предела поля capacity.
             */
            while (orders.size() == capacity) {
                PackingLog.log("очередь orders заполнена, " + orderId + " ждёт: вызываю spaceWaitQueue.await()");

                /**
                 * Поток, который взял lock, встаёт в очередь объекта из поля spaceWaitQueue.
                 * Эта очередь хранит потоки, которые ждут свободное место в очереди orders.
                 */
                spaceWaitQueue.await();
            }

            orders.addLast(orderId);
            PackingLog.log("добавил " + orderId + " в orders, размер " + orders.size() + ": вызываю orderWaitQueue.signal()");

            /**
             * В очереди orders появился элемент (заказ).
             * Будим поток из очереди объекта из поля orderWaitQueue.
             * Этот поток в методе take попытается взять lock, чтобы забрать из очереди orders появившийся элемент (заказ).
             */
            orderWaitQueue.signal();
        } finally {
            lock.unlock();
        }
    }

    /** Забирает первый заказ из очереди orders. Если очередь пуста, поток ждёт в очереди объекта из поля orderWaitQueue. */
    public String take() throws InterruptedException {
        lock.lock();
        try {
            /**
             * Цикл проверяет, пуста ли очередь orders.
             */
            while (orders.isEmpty()) {
                PackingLog.log("очередь orders пуста: вызываю orderWaitQueue.await()");

                /**
                 * Поток, который взял lock, встаёт в очередь объекта из поля orderWaitQueue.
                 * Эта очередь хранит потоки, которые ждут появления заказа в очереди orders.
                 */
                orderWaitQueue.await();
            }

            String orderId = orders.removeFirst();
            PackingLog.log("взял " + orderId + " из orders, размер " + orders.size() + ": вызываю spaceWaitQueue.signal()");

            /**
             * В очереди orders освободилось место.
             * Будим поток из очереди объекта из поля spaceWaitQueue.
             * Этот поток в методе put попытается взять lock, чтобы положить в очередь orders свой элемент (заказ).
             */
            spaceWaitQueue.signal();

            return orderId;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Возвращает оценку, сколько потоков сейчас припаркованы в очереди объекта из поля {@code orderWaitQueue}.
     *
     * <p>Стол упаковки кладёт и забирает заказы без этого метода. Метод {@code packersWaiting}
     * нужен, чтобы снаружи увидеть состояние очереди ожидания, а не чтобы положить или забрать заказ.
     *
     * <p>Поток попадает в эту очередь, когда вызывает метод {@code take}, видит пустую очередь {@code orders}
     * и вызывает {@code await}. Для виртуального потока сон в {@code await} — это {@code park}.
     *
     * <p>Имя {@code packersWaiting} в этом примере указывает на потоки с задачей {@code Packer}:
     * забрать заказ из очереди {@code orders}, упаковать его и взять следующий.
     *
     * <p>Число приблизительное и служит только верхней границей: поток может выйти из ожидания
     * из-за {@code interrupt} или таймаута. По этому числу нельзя решать, класть заказ в очередь {@code orders} или нет.
     *
     * <p>Метод сначала берёт {@code lock}, потому что {@code getWaitQueueLength} можно вызывать
     * только пока поток держит этот {@code lock}. Затем метод спрашивает у {@code lock},
     * сколько потоков ждут у объекта из поля {@code orderWaitQueue}.
     *
     * @return оценка числа потоков в очереди объекта из поля {@code orderWaitQueue}
     */
    public int packersWaiting() {
        lock.lock();
        try {
            return lock.getWaitQueueLength(orderWaitQueue);
        } finally {
            lock.unlock();
        }
    }
}
