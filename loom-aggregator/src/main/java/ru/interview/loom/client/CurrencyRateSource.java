package ru.interview.loom.client;

import java.time.Duration;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.support.ScenarioOptions;

/**
 * Источник курса валют: основной сервис и его зеркала.
 *
 * <p>Узкий интерфейс: сервисам отчёта нужен только курс, а не весь HTTP-клиент.
 * Реализация — {@link ExternalServicesClient}.</p>
 */
public interface CurrencyRateSource {

    /**
     * Запрашивает курс валюты у основного сервиса.
     *
     * @param currency код валюты
     * @param scenario сценарий запроса
     * @return курс к доллару
     * @throws UpstreamException если сервис ответил ошибкой
     */
    CurrencyRate currencyRate(String currency, ScenarioOptions scenario);

    /**
     * Запрашивает курс валюты у конкретного зеркала (основной сервис — зеркало {@code main}).
     *
     * @param currency код валюты
     * @param mirror   имя зеркала, например {@code mirror-b}
     * @param delay    задержка ответа заглушки
     * @param fail     ответить ли ошибкой
     * @return курс к доллару; поле {@code source} — имя ответившего зеркала
     * @throws UpstreamException если зеркало ответило ошибкой
     */
    CurrencyRate currencyRate(String currency, String mirror, Duration delay, boolean fail);
}
