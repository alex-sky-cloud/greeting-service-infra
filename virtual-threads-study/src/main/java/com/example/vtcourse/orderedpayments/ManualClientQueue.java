package com.example.vtcourse.orderedpayments;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Очередь одного клиента, собранная вручную: {@code LinkedBlockingQueue} и один виртуальный поток.
 *
 * <p>Класс делает то же, что {@code Executors.newSingleThreadExecutor(factory)} в {@link ClientPaymentQueues},
 * только без исполнителя. Он нужен, чтобы увидеть, что лежит внутри исполнителя:
 * <ul>
 *     <li>{@code LinkedBlockingQueue<Payment>} — потокобезопасная очередь:
 *         <ul>
 *             <li>один поток кладёт в неё платежи;</li>
 *             <li>другой поток забирает их;</li>
 *             <li>блокировка внутри очереди не даёт испортить содержимое.</li>
 *         </ul>
 *     </li>
 *     <li>рабочий виртуальный поток в цикле вызывает {@code take()}:
 *         <ul>
 *             <li>если очередь пуста, {@code take()} паркует поток до появления платежа.</li>
 *         </ul>
 *     </li>
 * </ul>
 *
 * <p>Откуда берётся порядок:
 * <ul>
 *     <li>сама очередь порядок не гарантирует, если из неё читают несколько потоков;</li>
 *     <li>порядок даёт то, что читатель ровно один.</li>
 * </ul>
 */
public class ManualClientQueue implements AutoCloseable {

    // особый объект «стоп»: рабочий поток, достав его из очереди, выходит из цикла
    private static final Payment STOP_SIGNAL = new Payment("стоп", 0, 0);

    // потокобезопасная очередь платежей этого клиента
    private final BlockingQueue<Payment> payments = new LinkedBlockingQueue<>();

    private final ClientAccount account;

    private final BankGateway bank;

    private final TimeLog log;

    private final Thread worker;

    /**
     * Создаёт очередь клиента и сразу запускает её рабочий виртуальный поток.
     *
     * @param clientName имя клиента, например {@code "Иванов"}
     * @param bank       внешняя проверка платежа
     * @param log        журнал с временем и именем потока
     */
    public ManualClientQueue(String clientName, BankGateway bank, TimeLog log) {
        this.account = new ClientAccount(clientName);
        this.bank = bank;
        this.log = log;

        // поток запускается последним, когда все поля уже заполнены
        this.worker = Thread.ofVirtual().name("manual-" + clientName).start(this::runLoop);
    }

    /**
     * Кладёт платёж в конец очереди и сразу возвращает управление.
     *
     * @param payment платёж этого клиента
     */
    public void submit(Payment payment) {
        payments.add(payment);
    }

    /**
     * Цикл рабочего потока: забрать платёж, провести, забрать следующий.
     *
     * <ul>
     *     <li>пока платёж проводится, следующий платёж ждёт в {@code LinkedBlockingQueue};</li>
     *     <li>цикл заканчивается, когда рабочий поток достаёт {@code STOP_SIGNAL}.</li>
     * </ul>
     */
    private void runLoop() {
        while (true) {
            Payment payment;

            try {
                payment = payments.take();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }

            if (payment == STOP_SIGNAL) {
                return;
            }

            process(payment);
        }
    }

    /**
     * Проводит один платёж: ждёт проверку банка, затем меняет баланс.
     *
     * @param payment платёж этого клиента
     */
    private void process(Payment payment) {
        try {
            bank.check(payment);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
        }

        boolean applied = account.apply(payment);
        String result = applied ? "проведён" : "ОТКЛОНЁН";
        log.print(payment.clientName() + ": платёж " + payment.sequenceNumber() + " " + result
                + ", баланс " + account.getBalance());
    }

    /**
     * Возвращает счёт клиента. Вызывать после {@link #close()}.
     *
     * @return счёт клиента
     */
    public ClientAccount account() {
        return account;
    }

    /**
     * Кладёт в конец очереди {@code STOP_SIGNAL} и ждёт, пока рабочий поток проведёт все платежи до него.
     *
     * @throws InterruptedException если вызывающий поток прервали во время ожидания
     */
    @Override
    public void close() throws InterruptedException {
        payments.add(STOP_SIGNAL);
        worker.join();
    }
}
