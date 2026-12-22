package ru.interview.loom.reentrantlock.condition;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Склад: два упаковщика и пять оплаченных заказов, на столе помещаются два заказа.
 * Метод main запускает virtual thread и передаёт ему задачу Packer или Checkout.
 */
public class PackingDemo {

    private static final int TABLE_CAPACITY = 2;

    private static final int PACKERS = 2;

    private static final int ORDERS = 5;

    private static final long CHECKOUT_GAP_MILLIS = 20;

    public static void main(String[] args) throws InterruptedException {
        PackingTable table = new PackingTable(TABLE_CAPACITY);

        // считает упакованные заказы: main ждёт, пока счётчик дойдёт до нуля
        CountDownLatch packed = new CountDownLatch(ORDERS);

        // упаковщики приходят на смену раньше первого заказа; имя потока = имя класса задачи + номер
        List<Thread> packers = new ArrayList<>();
        for (int number = 1; number <= PACKERS; number++) {
            Thread packer = Thread.ofVirtual().name("Packer-" + number).start(new Packer(table, packed));
            packers.add(packer);

            // orders ещё пуста, поэтому take вызывает notEmpty.await(); ждём этого, чтобы Packer-1 стоял в очереди первым
            while (table.packersWaiting() < number) {
                Thread.onSpinWait();
            }
        }
        PackingLog.log("в очереди notEmpty спят потоков: " + table.packersWaiting());

        // покупатели оплачивают заказы один за другим
        List<Thread> checkouts = new ArrayList<>();
        for (int number = 1; number <= ORDERS; number++) {
            Thread checkout = Thread.ofVirtual().name("Checkout-" + number).start(new Checkout(table, "order-" + number));
            checkouts.add(checkout);

            Thread.sleep(CHECKOUT_GAP_MILLIS);
        }

        for (Thread checkout : checkouts) {
            checkout.join();
        }

        // ждём, пока упакуют все заказы
        packed.await();

        // заканчиваем смену: await упаковщика бросит InterruptedException
        for (Thread packer : packers) {
            packer.interrupt();
        }

        for (Thread packer : packers) {
            packer.join();
        }
        PackingLog.log("все заказы упакованы");
    }

    private PackingDemo() {
    }
}
