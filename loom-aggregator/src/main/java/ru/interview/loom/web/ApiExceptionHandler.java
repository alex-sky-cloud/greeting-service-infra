package ru.interview.loom.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.model.ErrorResponse;
import ru.interview.loom.report.ReportTimeoutException;
import ru.interview.loom.support.RequestClock;

/**
 * Превращает исключения агрегатора в HTTP-ответы.
 *
 * <ul>
 *   <li>{@link UpstreamException} — {@code 502 Bad Gateway}: упал внешний сервис;</li>
 *   <li>{@link ReportTimeoutException} — {@code 504 Gateway Timeout}: истёк общий таймаут;</li>
 *   <li>{@link UnsupportedOperationException} — {@code 501 Not Implemented}: задание ещё не сделано.</li>
 * </ul>
 */
@RestControllerAdvice(basePackages = "ru.interview.loom.web")
public class ApiExceptionHandler {

    /** Пишет ошибки ответа в {@code app.log} (порог файла — {@code ERROR}). */
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /**
     * Создаёт обработчик; Spring вызывает конструктор сам.
     */
    public ApiExceptionHandler() {
    }

    /**
     * Ответ на сбой внешнего сервиса.
     *
     * @param failure исключение
     * @param request HTTP-запрос
     * @return {@code 502} с именем сервиса
     */
    @ExceptionHandler(UpstreamException.class)
    public ResponseEntity<ErrorResponse> upstreamFailure(UpstreamException failure, HttpServletRequest request) {
        log.error("сбой внешнего сервиса {}: {}", failure.service(), failure.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorResponse("upstream_failure", failure.service(), failure.getMessage(), elapsed(request)));
    }

    /**
     * Ответ на истёкший таймаут.
     *
     * @param failure исключение
     * @param request HTTP-запрос
     * @return {@code 504}
     */
    @ExceptionHandler(ReportTimeoutException.class)
    public ResponseEntity<ErrorResponse> timeout(ReportTimeoutException failure, HttpServletRequest request) {
        log.error("таймаут агрегатора: {}", failure.getMessage());
        return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                .body(new ErrorResponse("timeout", null, failure.getMessage(), elapsed(request)));
    }

    /**
     * Ответ на ещё не реализованное задание.
     *
     * @param failure исключение
     * @param request HTTP-запрос
     * @return {@code 501}
     */
    @ExceptionHandler(UnsupportedOperationException.class)
    public ResponseEntity<ErrorResponse> notImplemented(UnsupportedOperationException failure,
                                                        HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(new ErrorResponse("not_implemented", null, failure.getMessage(), elapsed(request)));
    }

    /**
     * Сколько прошло с начала обработки запроса.
     *
     * @param request HTTP-запрос с атрибутом {@link ReportController#CLOCK_ATTRIBUTE}
     * @return миллисекунды или {@code -1}, если атрибута нет
     */
    private static long elapsed(HttpServletRequest request) {
        return request.getAttribute(ReportController.CLOCK_ATTRIBUTE) instanceof RequestClock clock
                ? clock.elapsedMs()
                : -1;
    }
}
