package ru.interview.loom.printerqueue;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Точка входа примера с офисным принтером.
 * <p>Пример из раздела «Место вызова» файла README.md.</p>
 * <ol>
 *   <li>Создаёт фабрику {@code virtual thread} с именами {@code office-worker-1}, {@code office-worker-2} и так далее.</li>
 *   <li>Через {@link ExecutorService} запускает по одному {@code virtual thread} на каждый чек.</li>
 *   <li>Каждый офисный поток отправляет чек в {@link OfficePrinter}.</li>
 * </ol>
 */
public class OfficePrintStarter {

    /** Префикс имён офисных {@code virtual thread}. */
    private static final String WORKER_NAME_PREFIX = "office-worker-";

    /** Номер первого офисного {@code virtual thread}. */
    private static final long FIRST_WORKER_NUMBER = 1L;

    /** Префикс номера чека. */
    private static final String RECEIPT_ID_PREFIX = "A-";

    /** Номер первого чека. */
    private static final int FIRST_RECEIPT_NUMBER = 1;

    /** Время печати каждого чека в миллисекундах. */
    private static final List<Long> PRINT_DURATIONS_MILLIS = List.of(400L, 150L, 600L, 100L, 250L);

    /** Ёмкость очереди принтера. */
    private static final int QUEUE_CAPACITY = OfficePrinter.DEFAULT_QUEUE_CAPACITY;

    /**
     * Закрытый конструктор.
     * <ul>
     *   <li>Класс содержит только {@link #main(String[])}, создавать его объекты не нужно.</li>
     * </ul>
     */
    private OfficePrintStarter() {
    }

    /**
     * Запускает пример.
     * <ol>
     *   <li>Создаёт {@link ThreadFactory} с именами офисных {@code virtual thread}.</li>
     *   <li>Открывает {@link OfficePrinter}, затем {@link ExecutorService}.</li>
     *   <li>Отправляет чеки на печать.</li>
     *   <li>Закрывает сначала {@link ExecutorService}, затем принтер.</li>
     * </ol>
     *
     * @param args аргументы командной строки, не используются
     * @throws InterruptedException если главный поток прервали при закрытии принтера
     */
    public static void main(String[] args) throws InterruptedException {
        // Фабрика virtual thread с именами office-worker-1, office-worker-2 и так далее
        ThreadFactory officeFactory = Thread.ofVirtual()
                .name(WORKER_NAME_PREFIX, FIRST_WORKER_NUMBER)
                .factory();

        // Внешний try держит принтер: он закроется последним и допечатает все чеки
        try (OfficePrinter printer = new OfficePrinter(QUEUE_CAPACITY)) {
            // Внутренний try держит ExecutorService: close() ждёт, пока все офисные потоки отправят чеки
            try (ExecutorService executor = Executors.newThreadPerTaskExecutor(officeFactory)) {
                // Для каждого времени печати запускаем офисный virtual thread с новым чеком
                for (int jobIndex = 0; jobIndex < PRINT_DURATIONS_MILLIS.size(); jobIndex++) {
                    // Номер чека начинается с FIRST_RECEIPT_NUMBER
                    int receiptNumber = FIRST_RECEIPT_NUMBER + jobIndex;
                    // Полный номер чека, например A-1
                    String receiptId = RECEIPT_ID_PREFIX + receiptNumber;
                    // Время печати этого чека
                    long durationMillis = PRINT_DURATIONS_MILLIS.get(jobIndex);
                    // Офисный virtual thread вызывает отдельный метод отправки
                    executor.submit(() -> sendReceipt(printer, receiptId, durationMillis));
                }
            }
        }
    }

    /**
     * Отправляет один чек из офисного {@code virtual thread}.
     * <ol>
     *   <li>Вызывает {@link OfficePrinter#printReceipt(String, long)}.</li>
     *   <li>При прерывании восстанавливает флаг interrupt.</li>
     * </ol>
     *
     * @param printer        принтер
     * @param receiptId      номер чека
     * @param durationMillis время печати в миллисекундах
     */
    private static void sendReceipt(OfficePrinter printer, String receiptId, long durationMillis) {
        try {
            // Кладём задание в очередь принтера
            printer.printReceipt(receiptId, durationMillis);
        } catch (InterruptedException interruptedException) {
            // Восстанавливаем флаг прерывания
            Thread.currentThread().interrupt();
        }
    }
}
