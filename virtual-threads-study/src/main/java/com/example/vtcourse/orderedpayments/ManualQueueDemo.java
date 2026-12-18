package com.example.vtcourse.orderedpayments;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Тот же правильный вариант, но очередь клиента собрана вручную.
 *
 * <p>Чем отличается от {@link OrderedPaymentsDemo}:
 * <ul>
 *     <li>очередь — {@code LinkedBlockingQueue};</li>
 *     <li>читатель — один виртуальный поток;</li>
 *     <li>{@code newSingleThreadExecutor} нет.</li>
 * </ul>
 *
 * <p>Что совпадает:
 * <ul>
 *     <li>итог такой же, как у {@link OrderedPaymentsDemo};</li>
 *     <li>имена потоков другие: {@code manual-Иванов};</li>
 *     <li>исполнитель с одним потоком — это та же потокобезопасная очередь с одним читателем.</li>
 * </ul>
 */
public class ManualQueueDemo {

    /**
     * Главный поток раздаёт платежи по ручным очередям клиентов, затем закрывает очереди и печатает итог.
     *
     * @param args не используются
     * @throws InterruptedException если главный поток прервали во время ожидания
     */
    public static void main(String[] args) throws InterruptedException {
        BankGateway bank = new BankGateway();
        TimeLog log = new TimeLog();

        // справочник «имя клиента → ручная очередь клиента»
        Map<String, ManualClientQueue> queues = new ConcurrentHashMap<>();

        for (Payment payment : PaymentFeed.arrivalOrder()) {
            ManualClientQueue clientQueue = queues.computeIfAbsent(
                    payment.clientName(),
                    clientName -> new ManualClientQueue(clientName, bank, log));
            clientQueue.submit(payment);
        }

        List<ClientAccount> accounts = new ArrayList<>();

        for (ManualClientQueue clientQueue : queues.values()) {
            clientQueue.close();
            accounts.add(clientQueue.account());
        }

        PaymentReport.print(accounts, log.elapsedMillis(), bank);
    }
}
