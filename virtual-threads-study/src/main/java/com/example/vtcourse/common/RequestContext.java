package com.example.vtcourse.common;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Пользователь, от имени которого выполняется текущий запрос. Его читают готовые сервисы тем 04 и 05.
 */
public final class RequestContext {

    /** Имя пользователя текущего запроса. Привязывается на время обработки запроса. */
    public static final ScopedValue<String> USER = ScopedValue.newInstance();

    /** Имя, которое пишется в журнал, если запрос выполняется ни от чьего имени. */
    public static final String ANONYMOUS = "anonymous";

    private RequestContext() {
    }

    /** Пользователь текущего запроса или {@link #ANONYMOUS}, если пользователь не привязан. */
    public static String currentUser() {
        return USER.orElse(ANONYMOUS);
    }
}
