package com.example.vtcourse.orderedpayments;

/**
 * Правильный вариант: у каждого клиента свой исполнитель с одним виртуальным потоком.
 *
 * <p>Что увидеть в выводе:
 * <ul>
 *     <li>платежи одного клиента выполняет один поток, например {@code client-Иванов}, по номерам 1, 2, 3 …;</li>
 *     <li>строки разных клиентов перемешаны по времени:
 *         <ul>
 *             <li>три потока работают одновременно;</li>
 *         </ul>
 *     </li>
 *     <li>фактическое время примерно равно времени самого длинного клиента, а не сумме проверок всех 22 платежей.</li>
 * </ul>
 */
public class OrderedPaymentsDemo {

    /**
     * Главный поток читает платежи в порядке поступления и раздаёт их по очередям клиентов.
     *
     * @param args не используются
     * @throws InterruptedException если главный поток прервали во время ожидания
     */
    public static void main(String[] args) throws InterruptedException {
        BankGateway bank = new BankGateway();
        TimeLog log = new TimeLog();
        ClientPaymentQueues queues = new ClientPaymentQueues(bank, log);

        // главный поток раздаёт платежи и не ждёт их проведения
        for (Payment payment : PaymentFeed.arrivalOrder()) {
            queues.submit(payment);
        }

        // ждём, пока каждый клиент проведёт все свои платежи
        queues.close();

        PaymentReport.print(queues.accounts(), log.elapsedMillis(), bank);
    }
}
