package com.example.vtcourse.orderedpayments;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Неправильный вариант для сравнения.
 *
 * <p>Что делает этот класс:
 * <ul>
 *     <li>каждый платёж получает свой виртуальный поток;</li>
 *     <li>счёт клиента защищён справедливым {@code ReentrantLock(true)}.</li>
 * </ul>
 *
 * <p>Что защищает lock:
 * <ul>
 *     <li>баланс от гонки: два потока не меняют {@code balance} одновременно;</li>
 *     <li>lock не знает номеров платежей.</li>
 * </ul>
 *
 * <p>Почему порядок ломается:
 * <ol>
 *     <li>поток платежа 5 закончил проверку банка за 25 мс;</li>
 *     <li>поток платежа 1 закончил проверку за 57 мс;</li>
 *     <li>поток платежа 5 первым встаёт в очередь lock и первым меняет баланс;</li>
 *     <li>списание отклоняется, потому что пополнения ещё не было.</li>
 * </ol>
 *
 * <p>Почему справедливый lock не помогает:
 * <ul>
 *     <li>он выдаёт lock в порядке прихода потоков к lock;</li>
 *     <li>не в порядке поступления платежей.</li>
 * </ul>
 */
public class UnorderedPaymentsDemo {

    /**
     * Запускает по виртуальному потоку на каждый из 22 платежей.
     *
     * <p>После завершения печатает, в каком порядке счета провели платежи.
     *
     * @param args не используются
     * @throws InterruptedException если главный поток прервали во время ожидания
     */
    public static void main(String[] args) throws InterruptedException {
        BankGateway bank = new BankGateway();
        TimeLog log = new TimeLog();

        // справочник «имя клиента → счёт клиента»
        Map<String, ClientAccount> accounts = new ConcurrentHashMap<>();

        // справочник «имя клиента → справедливый lock этого счёта»
        Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

        // каждый платёж — отдельный виртуальный поток payment-1, payment-2 ...
        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(
                Thread.ofVirtual().name("payment-", 1).factory())) {
            for (Payment payment : PaymentFeed.arrivalOrder()) {
                ClientAccount account = accounts.computeIfAbsent(payment.clientName(), ClientAccount::new);
                ReentrantLock accountLock = locks.computeIfAbsent(payment.clientName(), clientName -> new ReentrantLock(true));

                executor.execute(() -> process(account, accountLock, payment, bank, log));
            }
        }

        List<ClientAccount> report = new ArrayList<>(accounts.values());
        PaymentReport.print(report, log.elapsedMillis(), bank);
    }

    /**
     * Проводит один платёж в своём виртуальном потоке.
     *
     * <ul>
     *     <li>проверка банка идёт без lock, параллельно с другими платежами того же клиента;</li>
     *     <li>изменение баланса идёт под lock счёта.</li>
     * </ul>
     *
     * @param account     счёт клиента
     * @param accountLock справедливый lock этого счёта
     * @param payment     платёж
     * @param bank        проверка банка
     * @param log         журнал
     */
    private static void process(ClientAccount account, ReentrantLock accountLock, Payment payment,
                                BankGateway bank, TimeLog log) {
        try {
            bank.check(payment);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
        }

        accountLock.lock();

        try {
            boolean applied = account.apply(payment);
            String result = applied ? "проведён" : "ОТКЛОНЁН";
            log.print(payment.clientName() + ": платёж " + payment.sequenceNumber() + " " + result
                    + ", баланс " + account.getBalance());
        } finally {
            accountLock.unlock();
        }
    }
}
