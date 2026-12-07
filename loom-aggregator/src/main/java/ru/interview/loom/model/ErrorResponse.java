package ru.interview.loom.model;

/**
 * Тело ответа об ошибке.
 *
 * @param error     код ошибки: {@code upstream_failure}, {@code timeout}, {@code not_implemented}
 * @param service   какой внешний сервис виноват (или {@code null})
 * @param message   описание
 * @param elapsedMs сколько миллисекунд прошло до ответа
 */
public record ErrorResponse(String error, String service, String message, long elapsedMs) {
}
