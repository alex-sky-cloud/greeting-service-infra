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

    /** Наибольшее число заказов, которое одновременно может лежать в очереди orders. */
    private static final int TABLE_CAPACITY = 2;

    /** Сколько потоков забирают заказы из очереди orders. */
    private static final int PACKERS = 2;

    /** Сколько заказов положат в очередь orders за весь пример. */
    private static final int ORDERS = 5;

    /** Пауза в миллисекундах между запуском потоков, которые кладут заказ. */
    private static final long CHECKOUT_GAP_MILLIS = 20;

    public static void main(String[] args) throws InterruptedException {
        PackingTable table = new PackingTable(TABLE_CAPACITY);

        /**
         * Метод packed.await() держит метод main, пока потоки из класса Packer не заберут все пять заказов из очереди.
         * Поток с задачей Packer забирает заказ из очереди orders, упаковывает его и вызывает packed.countDown().
         * Сам вызов packed.countDown() находится в классе Packer (файл Packer.java, строка 41), потому что packed передаётся в конструктор Packer.
         * Тогда счётчик CountDownLatch уменьшен до нуля.
         * Это значит, что после вызова packed.await() внутри метода main главный поток продолжит выполнение кода.
         * Число ORDERS равно 5, потому что в примере кладут пять заказов. Это не вместимость стола capacity.
         */
        CountDownLatch packed = new CountDownLatch(ORDERS);

        /** Создаём потоки с задачей Packer, которые будут забирать заказы из очереди. */
        List<Thread> packers = new ArrayList<>();

        /** Цикл for запускает пять потоков, которые будут забирать заказы из очереди orders. */
        for (int number = 1; number <= PACKERS; number++) {

            Thread packer = Thread.ofVirtual()
                    .name("Packer-" + number)
                    .start(new Packer(table, packed));
            packers.add(packer);

            /**
             * Цикл опрашивает метод packersWaiting.
             * Метод packersWaiting отвечает, сколько потоков спят, ожидая появления заказа в очереди orders.
             * Эти потоки ждут, пока в очереди orders появится заказ, чтобы его забрать.
             * Цикл while нужен, чтобы не создавать следующий поток, пока предыдущий не уснул в ожидании заказа.
             * Условие while сравнивает packersWaiting() с переменной цикла for (number).
             * Когда поток уснул, условие перестаёт выполняться и создаётся следующий поток.
             * На первой итерации созданный поток через метод take в классе Packer попытался взять заказ из очереди.
             * Очередь была пуста, поэтому поток уснул.
             * Значит, packersWaiting вернёт единицу.
             * Так как это первая итерация и number равно 1, условие while не выполняется.
             * Из цикла while мы выходим, и начинается вторая итерация цикла for.
             */
            while (table.packersWaiting() < number) {
                Thread.onSpinWait();
            }
        }

        PackingLog.log("в очереди orderWaitQueue спят потоков: " + table.packersWaiting());

        /**
         * Цикл for выше уже создал пять потоков, которые были созданы для того, чтобы потреблять заказы.
         * Теперь мы запускаем цикл for, который будет добавлять заказы в очередь orders.
         * Создаём потоки с задачей Checkout: каждый кладёт один заказ в очередь orders.
         */
        List<Thread> checkouts = new ArrayList<>();
        for (int number = 1; number <= ORDERS; number++) {
            Thread checkout = Thread.ofVirtual().name("Checkout-" + number).start(new Checkout(table, "order-" + number));
            checkouts.add(checkout);

            /** Thread.sleep имитирует паузу между запуском потоков оформления заказа. */
            Thread.sleep(CHECKOUT_GAP_MILLIS);
        }

        /**
         * Метод join говорит методу main: подожди, пока этот поток закончит класть заказ.
         * Класс Checkout описывает задачу по попытке положить заказ в очередь.
         * Когда заказ ложится в очередь, главный поток должен подождать работу виртуальных потоков, которые формируют эту задачу.
         */
        for (Thread checkout : checkouts) {
            checkout.join();
        }

        /**
         * Потоки, которые потребляют заказы, оформлены как тип Packer.
         * Внутри своего метода run у них есть вызов packed.countDown — уменьшение счётчика.
         * Вызов packed.await() на строке 96 необходим, чтобы все задачи виртуальных потоков типа Packer выполнили работу по забору заказа.
         * Тогда метод main узнает, что пора ждать.
         * Метод packed.await() держит метод main здесь, пока не упакованы все пять заказов.
         * join у потоков с задачей Checkout этого не даёт: заказ уже лежит в очереди orders, его ещё не упаковали.
         */
        packed.await();

        /**
         * В объекте типа Packer в задаче run есть цикл while (true).
         * Этот цикл заставляет виртуальный поток работать бесконечно.
         * В нашей задаче есть предел на обработку только пяти заказов.
         * Поэтому мы искусственно вызываем interrupt, чтобы прервать ожидание потоков.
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
