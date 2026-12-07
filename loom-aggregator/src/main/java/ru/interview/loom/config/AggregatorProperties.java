package ru.interview.loom.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки агрегатора (префикс {@code aggregator}).
 *
 * <p>{@code timeout} — общий таймаут на весь ответ. Передаётся в
 * {@code StructuredTaskScope.Configuration.withTimeout(Duration)}: по истечении scope
 * отменяется, а {@code join()} бросает {@code ExecutionException} с причиной
 * {@code CancelledByTimeoutException}.</p>
 *
 * @param timeout общий таймаут на сборку отчёта
 */
@ConfigurationProperties("aggregator")
public record AggregatorProperties(Duration timeout) {
}
