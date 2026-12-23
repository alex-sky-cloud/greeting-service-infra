package com.example.vtcourse.t03.printer.service;

import com.example.vtcourse.t03.printer.domain.ReceiptPrinter;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;

/**
 * Тема 03. Пример рядом с задачей 3.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/03-locks-pinning-tasks.md}.
 *
 * <p>Класс показывает, что клиентам не нужны {@code ReentrantLock} и {@code tryLock},
 * если печать идёт через очередь.
 * <ul>
 *     <li>клиенты не ждут печать: метод {@link #printReceipt} сразу возвращается;</li>
 *     <li>очередь буферизует задания, поэтому чеки не теряются;</li>
 *     <li>метод {@link #start} создаёт {@code Executors.newThreadPerTaskExecutor} с фабрикой {@code printer-N} и запускает {@link #printFromQueue};</li>
 *     <li>воркер в цикле забирает задание через {@code take} и печатает.</li>
 * </ul>
 */
public class QueuePrinter implements AutoCloseable {

    private static final String STOP_SIGNAL = "__STOP__";

    private final BlockingQueue<String> jobs = new LinkedBlockingQueue<>();

    private final ReceiptPrinter printer;

    private ExecutorService executor;

    /**
     * Сохраняет принтер чеков. Воркер и {@code ExecutorService} ещё не запускаются.
     *
     * @param printer единственный принтер чеков на кассе
     */
    public QueuePrinter(ReceiptPrinter printer) {
        this.printer = printer;
    }

    /**
     * Создаёт {@code ExecutorService} через {@code newThreadPerTaskExecutor}.
     * Фабрика {@code Thread.ofVirtual().name("printer-", 1)} даёт потокам имена {@code printer-1}, {@code printer-2}, …
     * Запускает {@link #printFromQueue} как задачу-воркер.
     */
    public void start() {
        ThreadFactory printerThreads = Thread.ofVirtual().name("printer-", 1).factory();
        this.executor = Executors.newThreadPerTaskExecutor(printerThreads);
        this.executor.execute(this::printFromQueue);
    }

    /**
     * Клиент только кладёт ID чека в очередь через {@code add} и сразу возвращается.
     * Очередь {@code LinkedBlockingQueue} без лимита, {@code add} не отказывает.
     * Печать в этом вызове не начинается.
     *
     * @param receiptId номер чека, например {@code "A-1"}
     */
    public void printReceipt(String receiptId) {
        jobs.add(receiptId);
    }

    /**
     * Задача-воркер {@code ExecutorService}.
     * Метод {@code take} блокируется, пока очередь пуста.
     * Когда в очереди появляется чек, воркер забирает его и печатает.
     * Цикл заканчивается, когда воркер достаёт {@code STOP_SIGNAL}.
     */
    private void printFromQueue() {
        while (true) {
            String receiptId;

            try {
                receiptId = jobs.take();
            } catch (InterruptedException interruption) {
                Thread.currentThread().interrupt();
                return;
            }

            if (STOP_SIGNAL.equals(receiptId)) {
                return;
            }

            try {
                printer.print(receiptId);
                System.out.println(Thread.currentThread().getName() + " " + receiptId);
            } catch (InterruptedException interruption) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /**
     * Кладёт в конец очереди {@code STOP_SIGNAL}, чтобы {@code take} разблокировался,
     * и закрывает {@code ExecutorService}.
     * Ждёт, пока воркер напечатает все чеки до сигнала.
     */
    @Override
    public void close() {
        jobs.add(STOP_SIGNAL);
        if (executor != null) {
            executor.close();
        }
    }

    /**
     * Три кассы кладут чеки в очередь и сразу уходят.
     * Печатает задача-воркер в {@code ExecutorService}.
     *
     * @param args не используются
     */
    public static void main(String[] args) {
        ReceiptPrinter printer = new ReceiptPrinter();

        try (QueuePrinter queuePrinter = new QueuePrinter(printer)) {
            queuePrinter.start();
            queuePrinter.printReceipt("A-1");
            queuePrinter.printReceipt("A-2");
            queuePrinter.printReceipt("A-3");
        }

        System.out.println(printer.printed());
    }
}
