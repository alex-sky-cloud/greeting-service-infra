package ru.interview.loom.web;

import jakarta.servlet.http.HttpServletRequest;
import ru.interview.loom.support.RequestClock;

/**
 * Секундомер запроса в атрибуте {@link HttpServletRequest}.
 *
 * <p>Контроллеры запускают его в начале обработки, обработчик ошибок читает из него,
 * сколько прошло времени.</p>
 */
public final class RequestClockAttribute {

    /**
     * Атрибут запроса с моментом начала обработки: по нему обработчик ошибок считает время.
     */
    public static final String CLOCK_ATTRIBUTE = "requestClock";

    private RequestClockAttribute() {
    }

    /**
     * Запускает секундомер и кладёт его в атрибут запроса.
     *
     * @param request HTTP-запрос
     * @return секундомер
     */
    public static RequestClock startClock(HttpServletRequest request) {
        RequestClock clock = RequestClock.start();
        request.setAttribute(CLOCK_ATTRIBUTE, clock);
        return clock;
    }

    /**
     * Сколько прошло с начала обработки запроса.
     *
     * @param request HTTP-запрос с атрибутом {@link #CLOCK_ATTRIBUTE}
     * @return миллисекунды или {@code -1}, если атрибута нет
     */
    public static long elapsed(HttpServletRequest request) {
        return request.getAttribute(CLOCK_ATTRIBUTE) instanceof RequestClock clock
                ? clock.elapsedMs()
                : -1;
    }
}
