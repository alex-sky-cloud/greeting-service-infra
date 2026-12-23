package ru.interview.loom.printerqueue;

/**
 * Задание на печать одного чека.
 * <p>Пример из раздела «Модель задания на печать» файла README.md.</p>
 * <ul>
 *   <li>Хранит номер чека.</li>
 *   <li>Хранит имя {@code virtual thread} офисного работника, который отправил чек.</li>
 *   <li>Хранит время печати, чтобы имитировать разную нагрузку на принтер.</li>
 * </ul>
 */
public class PrintJob {

    /** Номер чека, например {@code A-1}. */
    private final String receiptId;

    /** Имя {@code virtual thread}, который отправил задание. */
    private final String senderName;

    /** Время печати чека в миллисекундах. */
    private final long printMillis;

    /**
     * Создаёт задание на печать.
     * <ol>
     *   <li>Запоминает номер чека.</li>
     *   <li>Запоминает имя отправителя.</li>
     *   <li>Запоминает время печати.</li>
     * </ol>
     *
     * @param receiptId   номер чека
     * @param senderName  имя {@code virtual thread} отправителя
     * @param printMillis время печати в миллисекундах
     */
    public PrintJob(String receiptId, String senderName, long printMillis) {
        this.receiptId = receiptId;
        this.senderName = senderName;
        this.printMillis = printMillis;
    }

    /**
     * Возвращает номер чека.
     * <ul>
     *   <li>Используется принтером при выводе в лог.</li>
     * </ul>
     *
     * @return номер чека
     */
    public String receiptId() {
        return receiptId;
    }

    /**
     * Возвращает имя отправителя.
     * <ul>
     *   <li>Показывает, какой {@code virtual thread} отправил чек.</li>
     * </ul>
     *
     * @return имя {@code virtual thread} отправителя
     */
    public String senderName() {
        return senderName;
    }

    /**
     * Возвращает время печати.
     * <ul>
     *   <li>Принтер спит это время, имитируя печать.</li>
     * </ul>
     *
     * @return время печати в миллисекундах
     */
    public long printMillis() {
        return printMillis;
    }
}
