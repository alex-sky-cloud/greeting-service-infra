package ru.interview.loom.client;

import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.ScenarioOptions;

/**
 * Источник биржевых котировок.
 *
 * <p>Узкий интерфейс: сервисам отчёта нужна только котировка.
 * Реализация — {@link ExternalServicesClient}.</p>
 */
public interface StockQuoteSource {

    /**
     * Запрашивает котировку на бирже.
     *
     * @param ticker   тикер
     * @param scenario сценарий запроса
     * @return котировка в USD
     * @throws UpstreamException если биржа ответила ошибкой (503 — сбой, 429 — перегрузка)
     */
    StockQuote stockQuote(String ticker, ScenarioOptions scenario);
}
