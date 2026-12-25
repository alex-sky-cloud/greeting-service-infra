package com.example.pinninglab.report;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-вход сервиса отчётов.
 *
 * <p>Какие пути есть:
 * <ul>
 *     <li>{@code GET /reports/{engine}/{orderId}} — печатает PDF в виртуальном потоке запроса;</li>
 *     <li>{@code GET /reports/isolated/{engine}/{orderId}} — печатает через {@link IsolatedPdfService} (задача 03.8);</li>
 *     <li>{@code GET /ping} — отвечает сразу: по задержке видно, свободны ли carrier.</li>
 * </ul>
 */
@RestController
public class ReportController {

    /** Варианты библиотеки PDF по имени из URL. */
    private final PdfEngines engines;

    /** Вызов библиотеки так, чтобы C-код не держал carrier HTTP-запроса. Задача 03.8. */
    private final IsolatedPdfService isolated;

    /**
     * Сохраняет каталог движков и сервис изолированной печати.
     *
     * @param engines  варианты библиотеки PDF
     * @param isolated вызов библиотеки через отдельный thread pool
     */
    public ReportController(PdfEngines engines, IsolatedPdfService isolated) {
        this.engines = engines;
        this.isolated = isolated;
    }

    /**
     * Печатает PDF прямо в виртуальном потоке HTTP-запроса.
     *
     * <p>Native frame библиотеки, если он есть, ляжет на стек этого потока.
     *
     * @param engine  имя движка: {@code java}, {@code native-callback}, {@code native-blocking}, {@code sync-write}
     * @param orderId номер заказа
     * @return сведения о PDF
     */
    @GetMapping("/reports/{engine}/{orderId}")
    public ReportResponse direct(@PathVariable String engine, @PathVariable String orderId) {
        byte[] pdf = engines.byName(engine).render(orderId);
        return new ReportResponse(orderId, engine, pdf.length, "direct", Thread.currentThread().toString());
    }

    /**
     * Печатает PDF через {@link IsolatedPdfService}.
     *
     * <p>Поток запроса не должен сам входить в C-код библиотеки.
     *
     * @param engine  имя движка
     * @param orderId номер заказа
     * @return сведения о PDF
     */
    @GetMapping("/reports/isolated/{engine}/{orderId}")
    public ReportResponse isolated(@PathVariable String engine, @PathVariable String orderId) {
        byte[] pdf = isolated.render(engine, orderId);
        return new ReportResponse(orderId, engine, pdf.length, "isolated", Thread.currentThread().toString());
    }

    /**
     * Отвечает сразу строкой {@code pong}.
     *
     * <p>Если все carrier заняты pinning, этот запрос ждёт в очереди планировщика.
     *
     * @return {@code pong} и имя потока
     */
    @GetMapping("/ping")
    public String ping() {
        return "pong " + Thread.currentThread();
    }

    /**
     * Отвечает HTTP 501, если метод задачи ещё не написан.
     *
     * @param failure исключение нерешённой задачи
     * @return описание ошибки
     */
    @ExceptionHandler(TaskNotSolvedException.class)
    public ProblemDetail notSolved(TaskNotSolvedException failure) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_IMPLEMENTED, failure.getMessage());
    }
}
