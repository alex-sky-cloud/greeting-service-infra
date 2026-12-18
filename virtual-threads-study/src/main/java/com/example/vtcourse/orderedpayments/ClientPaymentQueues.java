package com.example.vtcourse.orderedpayments;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Очередь платежей на каждого клиента.
 *
 * <p>Правило порядка:
 * <ul>
 *     <li>платежи одного клиента идут строго по очереди;</li>
 *     <li>платежи разных клиентов идут одновременно.</li>
 * </ul>
 *
 * <p>Как устроено:
 * <ul>
 *     <li>поле {@code queues} — это не очередь, а справочник:
 *         <ul>
 *             <li>карта «имя клиента → исполнитель клиента»;</li>
 *             <li>по имени клиента находится его исполнитель.</li>
 *         </ul>
 *     </li>
 *     <li>исполнитель клиента создаёт {@code Executors.newSingleThreadExecutor(factory)}:
 *         <ul>
 *             <li>внутри лежит потокобезопасная очередь задач {@code LinkedBlockingQueue};</li>
 *             <li>рабочий поток ровно один, и он виртуальный.</li>
 *         </ul>
 *     </li>
 *     <li>рабочий поток берёт задачи из {@code LinkedBlockingQueue} по одной:
 *         <ul>
 *             <li>порядок — порядок добавления;</li>
 *             <li>следующую задачу он берёт только после предыдущей.</li>
 *         </ul>
 *     </li>
 * </ul>
 *
 * <p>Почему система остаётся многопоточной:
 * <ul>
 *     <li>три клиента — три исполнителя — три виртуальных потока;</li>
 *     <li>потоки работают одновременно;</li>
 *     <li>порядок соблюдается внутри одного клиента.</li>
 * </ul>
 */
public class ClientPaymentQueues implements AutoCloseable {

    // сколько секунд close() ждёт, пока каждый клиент доделает свои платежи
    private static final long CLOSE_TIMEOUT_SECONDS = 30;

    // справочник «имя клиента → исполнитель с одним виртуальным потоком и LinkedBlockingQueue внутри»
    private final Map<String, ExecutorService> queues = new ConcurrentHashMap<>();

    // справочник «имя клиента → счёт клиента»; счёт трогает только поток этого клиента
    private final Map<String, ClientAccount> accounts = new ConcurrentHashMap<>();

    private final BankGateway bank;

    private final TimeLog log;

    /**
     * Создаёт пустой набор очередей. Очередь клиента появится при его первом платеже.
     *
     * @param bank внешняя проверка платежа, занимает разное время
     * @param log  журнал с временем и именем потока
     */
    public ClientPaymentQueues(BankGateway bank, TimeLog log) {
        this.bank = bank;
        this.log = log;
    }

    /**
     * Ставит платёж в конец очереди его клиента и сразу возвращает управление.
     *
     * <p>Шаги:
     * <ol>
     *     <li>{@code computeIfAbsent} ищет исполнитель клиента в карте {@code queues}:
     *         <ul>
     *             <li>если клиента ещё нет, метод создаёт исполнитель и кладёт его в карту;</li>
     *             <li>{@code ConcurrentHashMap} создаёт ровно один исполнитель даже при одновременных вызовах.</li>
     *         </ul>
     *     </li>
     *     <li>{@code execute} кладёт задачу в {@code LinkedBlockingQueue} внутри исполнителя.</li>
     *     <li>вызывающий поток не ждёт проведения платежа и идёт принимать следующий.</li>
     * </ol>
     *
     * <p>Ограничение по порядку:
     * <ul>
     *     <li>порядок в очереди клиента совпадает с порядком вызовов {@code submit} для этого клиента;</li>
     *     <li>платежи одного клиента должен передавать один поток, в порядке поступления.</li>
     * </ul>
     *
     * @param payment платёж клиента
     */
    public void submit(Payment payment) {
        String clientName = payment.clientName();
        ExecutorService clientQueue = queues.computeIfAbsent(clientName, this::createClientQueue);
        ClientAccount account = accounts.computeIfAbsent(clientName, ClientAccount::new);

        clientQueue.execute(() -> process(account, payment));
    }

    /**
     * Создаёт исполнитель для одного клиента: один виртуальный поток и неограниченная {@code LinkedBlockingQueue}.
     *
     * <p>Поток получает имя {@code client-<имя>}, чтобы в журнале было видно, кто проводит платёж.
     *
     * @param clientName имя клиента, например {@code "Иванов"}
     * @return исполнитель, который выполняет задачи строго по одной
     */
    private ExecutorService createClientQueue(String clientName) {
        return Executors.newSingleThreadExecutor(Thread.ofVirtual().name("client-" + clientName).factory());
    }

    /**
     * Проводит один платёж. Метод выполняет поток клиента.
     *
     * <ol>
     *     <li>поток ждёт антифрод-проверку банка;</li>
     *     <li>затем меняет баланс счёта.</li>
     * </ol>
     *
     * <p>Пока поток клиента ждёт проверку:
     * <ul>
     *     <li>следующий платёж этого клиента лежит в очереди и не начинается;</li>
     *     <li>потоки других клиентов в это время работают.</li>
     * </ul>
     *
     * @param account счёт клиента
     * @param payment платёж клиента
     */
    private void process(ClientAccount account, Payment payment) {
        try {
            bank.check(payment);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            log.print(payment.clientName() + ": платёж " + payment.sequenceNumber() + " прерван");
            return;
        }

        boolean applied = account.apply(payment);
        String result = applied ? "проведён" : "ОТКЛОНЁН";
        log.print(payment.clientName() + ": платёж " + payment.sequenceNumber() + " " + result
                + ", баланс " + account.getBalance());
    }

    /**
     * Возвращает счета всех клиентов. Вызывать после {@link #close()}.
     *
     * @return счета клиентов
     */
    public Collection<ClientAccount> accounts() {
        return List.copyOf(accounts.values());
    }

    /**
     * Перестаёт принимать платежи и ждёт, пока каждый клиент доделает уже принятые.
     *
     * <ol>
     *     <li>{@code shutdown} у всех исполнителей:
     *         <ul>
     *             <li>новые задачи больше не принимаются;</li>
     *             <li>уже лежащие в очередях выполнятся.</li>
     *         </ul>
     *     </li>
     *     <li>метод ждёт завершения каждого исполнителя;</li>
     *     <li>исполнители завершаются параллельно, поэтому общее ожидание равно времени самого длинного клиента.</li>
     * </ol>
     *
     * @throws InterruptedException если главный поток прервали во время ожидания
     */
    @Override
    public void close() throws InterruptedException {
        for (ExecutorService clientQueue : queues.values()) {
            clientQueue.shutdown();
        }

        for (ExecutorService clientQueue : queues.values()) {
            clientQueue.awaitTermination(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }
    }
}
