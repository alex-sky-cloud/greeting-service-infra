package ru.interview.loom.report;

import java.time.Duration;

/**
 * Отчёт не собран за отведённое время.
 *
 * <p>Обработчик ошибок превращает это исключение в ответ {@code 504 Gateway Timeout}.</p>
 */
public class ReportTimeoutException extends RuntimeException {

    /**
     * Создаёт исключение.
     *
     * @param timeout истёкший таймаут
     * @param cause   исходная причина, обычно {@code CancelledByTimeoutException}
     */
    public ReportTimeoutException(Duration timeout, Throwable cause) {
        super("отчёт не собран за " + timeout.toMillis() + " мс", cause);
    }
}
