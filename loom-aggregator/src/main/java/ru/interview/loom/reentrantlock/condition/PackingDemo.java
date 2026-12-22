package ru.interview.loom.reentrantlock.condition;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Пример стола: очередь orders вмещает два заказа, в примере кладут пять заказов.
 * Метод main создаёт virtual thread и передаёт ему задачу Packer или задачу Checkout.
 * Задача Packer: забрать заказ из очереди orders, упаковать его и взять следующий.
 * Задача Checkout: положить один оплаченный заказ в очередь orders.
 */
public class PackingDemo {

    private static final int TABLE_CAPACITY = 2;

    private static final int PACKERS = 2;

    private static final int ORDERS = 5;

    private static final long CHECKOUT_GAP_MILLIS = 20;

    public static void main(String[] args) throws InterruptedException {
        PackingTable table = new PackingTable(TABLE_CAPACITY);

        /**
         * Барьер CountDownLatch. Метод main останавливается на packed.await(), пока потоки с задачей Packer не заберут заказы из очереди orders и не упакуют их.
         * Поток с задачей Packer забирает заказ из очереди orders, упаковывает его и вызывает packed.countDown().
         * Сам вызов packed.countDown() находится в классе Packer (файл Packer.java, строка 41), потому что packed передаётся в конструктор Packer.
         * Тогда счётчик CountDownLatch уменьшен до нуля.
         * Это значит, что после вызова packed.await() внутри метода main главный поток продолжит выполнение кода.
         * Число ORDERS равно 5, потому что в примере кладут пять заказов. Это не вместимость стола capacity.
         */
        CountDownLatch packed = new CountDownLatch(ORDERS);

        /** Создаём потоки с задачей Packer, которые будут забирать заказы из очереди. */
        List<Thread> packers = new ArrayList<>();


        for (int number = 1; number <= PACKERS; number++) {

            Thread packer = Thread.ofVirtual()
                    .name("Packer-" + number)
                    .start(new Packer(table, packed));
            packers.add(packer);

            /**
             * Цикл опрашивает метод packersWaiting.
             * Метод packersWaiting отвечает, сколько потоков спят в очереди объекта из поля orderWaitQueue.
             * Эти потоки ждут, пока в очереди orders появится заказ, чтобы его забрать.
             * Цикл нужен затем, чтобы main не создал следующий поток, пока предыдущий ещё не спит в ожидании заказа.
             */
            while (table.packersWaiting() < number) {
                Thread.onSpinWait();
            }
        }

        PackingLog.log("в очереди orderWaitQueue спят потоков: " + table.packersWaiting());

        /**
         * Создаём потоки с задачей Checkout: каждый кладёт один заказ в очередь orders.
         */
        List<Thread> checkouts = new ArrayList<>();
        for (int number = 1; number <= ORDERS; number++) {
            Thread checkout = Thread.ofVirtual().name("Checkout-" + number).start(new Checkout(table, "order-" + number));
            checkouts.add(checkout);

            Thread.sleep(CHECKOUT_GAP_MILLIS);
        }

        /**
         * Метод join говорит методу main: подожди, пока этот поток закончит класть заказ.
         */
        for (Thread checkout : checkouts) {
            checkout.join();
        }

        /**
         * Метод packed.await() держит метод main здесь, пока не упакованы все пять заказов.
         * join у потоков с задачей Checkout этого не даёт: заказ уже лежит в очереди orders, его ещё не упаковали.
         */
        packed.await();

        /**
         * Потоки с задачей Packer крутятся в while (true): забрать заказ, упаковать, взять следующий.
         * После пятой упаковки они снова ждут заказ, которого уже не будет.
         * Метод interrupt прерывает это ожидание, чтобы метод run вышел из цикла.
         */
        for (Thread packer : packers) {
            packer.interrupt();
        }

        /**
         * Метод join говорит методу main: подожди, пока эти потоки закончатся после interrupt.
         */
        for (Thread packer : packers) {
            packer.join();
        }
        PackingLog.log("все заказы упакованы");
    }

    private PackingDemo() {
    }
}
