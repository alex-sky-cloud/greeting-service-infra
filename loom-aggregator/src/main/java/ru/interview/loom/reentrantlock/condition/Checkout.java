package ru.interview.loom.reentrantlock.condition;

/**
 * Задача для потока: положить один оплаченный заказ в очередь orders.
 * Метод {@code main} класса {@code PackingDemo} создаёт поток и передаёт ему этот объект.
 */
public class Checkout implements Runnable {

    private final PackingTable table;

    private final String orderId;

    public Checkout(PackingTable table, String orderId) {
        this.table = table;
        this.orderId = orderId;
    }

    @Override
    public void run() {
        try {
            // если orders заполнена, put вызывает notFull.await() и ждёт, пока take освободит место
            table.put(orderId);
        } catch (InterruptedException interruption) {
            PackingLog.log("оформление " + orderId + " отменено");
        }
    }
}
