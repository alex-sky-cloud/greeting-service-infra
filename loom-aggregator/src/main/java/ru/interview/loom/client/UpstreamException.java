package ru.interview.loom.client;

/**
 * Сбой внешнего сервиса: заглушка вернула ошибку или недоступна.
 *
 * <p>Обработчик ошибок превращает это исключение в ответ {@code 502 Bad Gateway}
 * с именем виноватого сервиса.</p>
 */
public class UpstreamException extends RuntimeException {

    /**
     * Имя упавшего внешнего сервиса.
     */
    private final String service;

    /**
     * Создаёт исключение.
     *
     * @param service имя внешнего сервиса, например {@code stock}
     * @param message описание
     */
    public UpstreamException(String service, String message) {
        super(message);
        this.service = service;
    }

    /**
     * Создаёт исключение с причиной.
     *
     * @param service имя внешнего сервиса
     * @param message описание
     * @param cause   исходное исключение
     */
    public UpstreamException(String service, String message, Throwable cause) {
        super(message, cause);
        this.service = service;
    }

    /**
     * Какой внешний сервис упал.
     *
     * @return имя сервиса
     */
    public String service() {
        return service;
    }
}
