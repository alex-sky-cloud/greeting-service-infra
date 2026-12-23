package ru.interview.loom.printerqueue;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Офисный принтер, который печатает чеки из очереди по одному.
 * <p>Пример из раздела «Принтер с BlockingQueue» файла README.md.</p>
 * <ol>
 *   <li>Офисные {@code virtual thread} вызывают {@link #printReceipt(String, long)} и кладут задание в очередь.</li>
 *   <li>Очередь {@link LinkedBlockingQueue} ограничена по ёмкости, поэтому при переполнении отправители паркуются.</li>
 *   <li>Один фоновый {@code virtual thread} забирает задания через {@code take()} и печатает их.</li>
 *   <li>Метод {@link #close()} кладёт маркер остановки и ждёт, пока принтер допечатает все чеки.</li>
 * </ol>
 */
public class OfficePrinter implements AutoCloseable {

    /** Ёмкость очереди по умолчанию: столько заданий может ждать печати одновременно. */
    public static final int DEFAULT_QUEUE_CAPACITY = 100;

    /** Имя фонового {@code virtual thread} принтера. */
    private static final String PRINTER_THREAD_NAME = "printer-worker";

    /** Номер чека у маркера остановки. */
    private static final String STOP_RECEIPT_ID = "STOP";

    /** Имя отправителя у маркера остановки. */
    private static final String STOP_SENDER_NAME = "system";

    /** Время печати маркера остановки: маркер не печатается. */
    private static final long STOP_PRINT_MILLIS = 0L;

    /** Маркер остановки: получив его, поток принтера завершает работу. */
    private static final PrintJob STOP = new PrintJob(STOP_RECEIPT_ID, STOP_SENDER_NAME, STOP_PRINT_MILLIS);

    /** Ограниченная очередь заданий на печать. */
    private final BlockingQueue<PrintJob> queue;

    /** Фоновый {@code virtual thread}, который печатает задания. */
    private final Thread workerThread;

    /**
     * Создаёт принтер с ёмкостью очереди {@link #DEFAULT_QUEUE_CAPACITY}.
     * <ul>
     *   <li>Вызывает конструктор {@link #OfficePrinter(int)}.</li>
     * </ul>
     */
    public OfficePrinter() {
        this(DEFAULT_QUEUE_CAPACITY);
    }

    /**
     * Создаёт принтер с заданной ёмкостью очереди.
     * <ol>
     *   <li>Создаёт {@link LinkedBlockingQueue} с лимитом {@code queueCapacity}.</li>
     *   <li>Запускает фоновый {@code virtual thread} с именем {@code printer-worker}.</li>
     * </ol>
     *
     * @param queueCapacity максимальное число заданий в очереди
     */
    public OfficePrinter(int queueCapacity) {
        // Очередь с лимитом: при заполнении put() паркует отправителя
        this.queue = new LinkedBlockingQueue<>(queueCapacity);
        // Запускаем один virtual thread принтера, который разбирает очередь
        this.workerThread = Thread.ofVirtual()
                .name(PRINTER_THREAD_NAME)
                .start(this::processQueue);
    }

    /**
     * Отправляет чек на печать.
     * <ol>
     *   <li>Берёт имя текущего {@code virtual thread} как имя отправителя.</li>
     *   <li>Создаёт {@link PrintJob}.</li>
     *   <li>Кладёт задание в очередь через {@code put()}; если очередь полна, поток паркуется.</li>
     * </ol>
     *
     * @param receiptId   номер чека
     * @param printMillis время печати в миллисекундах
     * @throws InterruptedException если поток прервали во время ожидания места в очереди
     */
    public void printReceipt(String receiptId, long printMillis) throws InterruptedException {
        // Имя текущего virtual thread офисного работника
        String senderName = Thread.currentThread().getName();
        // Задание на печать
        PrintJob job = new PrintJob(receiptId, senderName, printMillis);
        System.out.println(senderName + " отправил чек " + receiptId + " в очередь");
        // Кладём задание и будим принтер, если он припаркован в take()
        queue.put(job);
    }

    /**
     * Цикл фонового потока принтера.
     * <ol>
     *   <li>Забирает задание через {@code take()}; при пустой очереди поток паркуется.</li>
     *   <li>Печатает задание, пока не получит маркер {@code STOP}.</li>
     *   <li>При прерывании восстанавливает флаг interrupt и завершается.</li>
     * </ol>
     */
    private void processQueue() {
        try {
            // Первое задание; при пустой очереди поток паркуется внутри take()
            PrintJob job = queue.take();
            // Печатаем задания одно за другим, пока не придёт маркер остановки STOP
            while (job != STOP) {
                print(job);
                // Следующее задание или парковка до его появления
                job = queue.take();
            }
        } catch (InterruptedException interruptedException) {
            // Восстанавливаем флаг прерывания
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Имитирует печать одного чека.
     * <ol>
     *   <li>Пишет в лог начало печати.</li>
     *   <li>Спит {@link PrintJob#printMillis()} миллисекунд.</li>
     *   <li>Пишет в лог окончание печати.</li>
     * </ol>
     *
     * @param job задание на печать
     * @throws InterruptedException если поток принтера прервали во время печати
     */
    private void print(PrintJob job) throws InterruptedException {
        // Имя потока принтера
        String printerName = Thread.currentThread().getName();
        System.out.println(printerName + " начал печать " + job.receiptId()
                + " от " + job.senderName() + " (" + job.printMillis() + " мс)");
        // Имитация печати
        Thread.sleep(job.printMillis());
        System.out.println(printerName + " напечатал " + job.receiptId());
    }

    /**
     * Останавливает принтер после печати всех заданий.
     * <ol>
     *   <li>Кладёт маркер {@code STOP} в конец очереди.</li>
     *   <li>Ждёт завершения фонового потока через {@code join()}.</li>
     * </ol>
     *
     * @throws InterruptedException если текущий поток прервали во время ожидания
     */
    @Override
    public void close() throws InterruptedException {
        // Маркер встаёт после всех отправленных заданий
        queue.put(STOP);
        // Ждём, пока принтер допечатает очередь
        workerThread.join();
    }
}
