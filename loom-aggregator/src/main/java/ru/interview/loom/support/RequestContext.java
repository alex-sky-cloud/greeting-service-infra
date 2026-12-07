package ru.interview.loom.support;

/**
 * Контекст запроса, который нужно передать во все подзадачи без параметров методов.
 *
 * <p><b>Задание 5</b> (см. {@code TASKS.md}): объявить здесь {@code ScopedValue<String>}
 * с идентификатором запроса, привязать его в контроллере через
 * {@code ScopedValue.where(...).call(...)} и читать в {@code ExternalServicesClient},
 * чтобы каждый исходящий запрос нёс заголовок {@code X-Request-Id}.</p>
 *
 * <p>Подзадачи, запущенные {@code fork()}, наследуют привязки {@code ScopedValue}
 * от владельца scope — в отличие от {@code ThreadLocal} ничего копировать не нужно.</p>
 */
public final class RequestContext {

    /**
     * Имя HTTP-заголовка с идентификатором запроса.
     */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    // TODO Задание 5: public static final ScopedValue<String> REQUEST_ID = ...

    /**
     * Утилитный класс: экземпляры не нужны.
     */
    private RequestContext() {
    }
}
