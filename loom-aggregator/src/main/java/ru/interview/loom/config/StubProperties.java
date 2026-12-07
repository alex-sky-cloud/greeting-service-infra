package ru.interview.loom.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки заглушек внешних сервисов (префикс {@code stub}).
 *
 * <p>Задержки задаёт сам агрегатор: он передаёт их заглушке параметром {@code delayMs}.
 * Так один и тот же эндпоинт отвечает быстро, медленно или с ошибкой в зависимости от сценария.</p>
 *
 * @param baseUrl            адрес заглушек; пустой — {@code http://localhost:<фактический порт>}
 * @param currencyDelay      задержка сервиса курса валют
 * @param stockDelay         задержка биржи
 * @param cryptoDelay        задержка сервиса криптовалют (для задания 1)
 * @param slowDelay          задержка «медленного» сервиса в сценарии {@code slow=...}
 * @param stockMaxConcurrent сколько одновременных запросов выдерживает биржа (больше — HTTP 429)
 * @param newsSources        источники новостей с их задержками
 * @param currencyMirrors    зеркала сервиса курса валют (для задания 3)
 */
@ConfigurationProperties("stub")
public record StubProperties(
        String baseUrl,
        Duration currencyDelay,
        Duration stockDelay,
        Duration cryptoDelay,
        Duration slowDelay,
        int stockMaxConcurrent,
        List<Endpoint> newsSources,
        List<Endpoint> currencyMirrors) {

    /**
     * Именованный внешний источник с задержкой ответа.
     *
     * @param name  имя источника, например {@code reuters} или {@code mirror-b}
     * @param delay обычная задержка ответа
     */
    public record Endpoint(String name, Duration delay) {
    }
}
