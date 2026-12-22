package ru.interview.loom.reentrantlock.condition;

import java.util.concurrent.CountDownLatch;

/**
 * Задача для потока: забрать заказ из очереди orders, 300 мс упаковать его и взять следующий.
 * Метод {@code main} класса {@code PackingDemo} создаёт поток и передаёт ему этот объект.
 * Работает, пока смену не закончат вызовом {@code interrupt()}.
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
                // если orders пуста, take вызывает notEmpty.await() и ждёт, пока put положит заказ
                String orderId = table.take();

                // упаковка коробки
                Thread.sleep(PACKING_MILLIS);
                PackingLog.log("упаковал " + orderId);

                // отмечаем ещё один упакованный заказ
                packed.countDown();
            }
        } catch (InterruptedException interruption) {
            PackingLog.log("смена закончилась");
        }
    }
}
