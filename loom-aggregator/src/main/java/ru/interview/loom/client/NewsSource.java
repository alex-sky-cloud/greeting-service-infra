package ru.interview.loom.client;

import java.time.Duration;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.support.ScenarioOptions;

/**
 * Источник новостей.
 *
 * <p>Узкий интерфейс: загрузчику новостей нужен только этот вызов.
 * Реализация — {@link ExternalServicesClient}.</p>
 */
public interface NewsSource {

    /**
     * Запрашивает новость у одного источника.
     *
     * @param source   имя источника из {@code stub.news-sources}
     * @param delay    обычная задержка источника
     * @param ticker   тикер, о котором нужна новость
     * @param scenario сценарий запроса
     * @return новость
     * @throws UpstreamException если источник ответил ошибкой
     */
    NewsItem news(String source, Duration delay, String ticker, ScenarioOptions scenario);
}
