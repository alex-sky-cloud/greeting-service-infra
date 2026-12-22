package ru.interview.loom.reentrantlock.condition;

import java.util.concurrent.CountDownLatch;

/**
 * Задача для потока: забрать заказ из очереди orders, упаковать его и взять следующий.
 * Метод main класса PackingDemo создаёт поток и передаёт ему этот объект.
 * Цикл while (true) сам не заканчивается. Метод interrupt прерывает ожидание следующего заказа.
 */
public class Packer implements Runnable {

    private static final long PACKING_MILLIS = 300;

    private final PackingTable table;

    private final CountDownLatch packed;

    public Packer(PackingTable table, CountDownLatch packed) {
        this.table = table;
        this.packed = packed;
    }

    @Override
    public void run() {
        try {
            while (true) {
                /**
                 * Если очередь orders пуста, метод take помещает поток в очередь объекта из поля orderWaitQueue.
                 */
                String orderId = table.take();

                /**
                 * Упаковать заказ. Поток в эти 300 мс не держит lock.
                 */
                Thread.sleep(PACKING_MILLIS);
                PackingLog.log("упаковал " + orderId);

                /**
                 * Сообщаем барьеру packed: этот заказ уже упакован.
                 */
                packed.countDown();
            }
        } catch (InterruptedException interruption) {
            PackingLog.log("ожидание следующего заказа прервано");
        }
    }
}
