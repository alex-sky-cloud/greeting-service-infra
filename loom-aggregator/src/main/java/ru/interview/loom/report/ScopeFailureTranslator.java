package ru.interview.loom.report;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope.CancelledByTimeoutException;
import org.springframework.stereotype.Component;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.config.AggregatorProperties;

/**
 * Переводит ошибку {@code join()} внешнего scope в исключение, которое понимает
 * обработчик ошибок: {@link ReportTimeoutException} ({@code 504}) или
 * {@link UpstreamException} ({@code 502}).
 */
@Component
public class ScopeFailureTranslator {

    private final AggregatorProperties aggregatorProperties;

    /**
     * Создаёт переводчик.
     *
     * @param aggregatorProperties настройки агрегатора (таймаут для сообщения {@code 504})
     */
    public ScopeFailureTranslator(AggregatorProperties aggregatorProperties) {
        this.aggregatorProperties = aggregatorProperties;
    }

    /**
     * Превращает {@code ExecutionException} из {@code join()} в исключение приложения.
     *
     * <p>Причина ({@code getCause()}) — исключение первой упавшей подзадачи или
     * {@link CancelledByTimeoutException}, если сработал таймаут.</p>
     *
     * @param failure исключение из {@code join()}
     * @return исключение для обработчика ошибок
     */
    public RuntimeException translate(ExecutionException failure) {
        return switch (failure.getCause()) {
            case CancelledByTimeoutException timeout ->
                    new ReportTimeoutException(aggregatorProperties.timeout(), timeout);
            case UpstreamException upstream -> upstream;
            case null, default -> new UpstreamException("unknown", String.valueOf(failure.getMessage()), failure);
        };
    }
}
