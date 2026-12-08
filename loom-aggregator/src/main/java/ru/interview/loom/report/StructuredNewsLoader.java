package ru.interview.loom.report;

import java.util.List;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Joiner;
import java.util.concurrent.ThreadFactory;
import org.springframework.stereotype.Component;
import ru.interview.loom.client.NewsSource;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ScenarioOptions;

/**
 * Загрузка новостей из всех источников во <b>вложенном</b> {@link StructuredTaskScope}.
 *
 * <p>Вызывается из подзадачи «news» внешнего scope {@link StructuredReportService}:
 * эта подзадача сама становится владельцем вложенного scope, и получается дерево задач.</p>
 */
@Component
public class StructuredNewsLoader {

    // Именованные виртуальные потоки news-N: в логах их видно рядом с report-N
    private static final ThreadFactory NEWS_THREADS = Thread.ofVirtual().name("news-", 0).factory();

    private final NewsSource newsSource;
    private final SubtaskTracker tracker;
    private final StubProperties stubProperties;

    /**
     * Создаёт загрузчик.
     *
     * @param newsSource     источник новостей
     * @param tracker        лог и счётчики подзадач
     * @param stubProperties настройки заглушек (список источников новостей)
     */
    public StructuredNewsLoader(NewsSource newsSource, SubtaskTracker tracker, StubProperties stubProperties) {
        this.newsSource = newsSource;
        this.tracker = tracker;
        this.stubProperties = stubProperties;
    }

    /**
     * Загружает новости из всех источников во вложенном scope.
     *
     * <p>Joiner {@code allSuccessfulOrThrow(Function)} возвращает из {@code join()} список
     * результатов в порядке {@code fork()}, а при сбое бросает исключение, которое строит
     * переданная функция. Третий параметр типа {@code R_X} (новое в Java 27) позволяет
     * бросать своё {@link UpstreamException} вместо {@code ExecutionException}.</p>
     *
     * @param ticker   тикер
     * @param scenario сценарий
     * @param clock    секундомер запроса
     * @return новости из всех источников
     * @throws InterruptedException если внешний scope отменили (сбой соседа или таймаут)
     */
    public List<NewsItem> loadNews(String ticker, ScenarioOptions scenario, RequestClock clock)
            throws InterruptedException {
        // Вложенный scope: подзадача «news» сама становится владельцем — получается дерево
        try (var newsScope = StructuredTaskScope.open(
                Joiner.<NewsItem, UpstreamException>allSuccessfulOrThrow(StructuredNewsLoader::asNewsFailure),
                configuration -> configuration.withName("news-" + ticker).withThreadFactory(NEWS_THREADS))) {
            for (StubProperties.Endpoint source : stubProperties.newsSources()) {
                newsScope.fork(() -> tracker.track("news:" + source.name(), clock,
                        () -> newsSource.news(source.name(), source.delay(), ticker, scenario)));
            }
            // Если внешний scope отменён, этот поток прерывают и join() бросает InterruptedException;
            // close() вложенного scope отменит и дождётся источников
            return newsScope.join();
        }
    }

    /**
     * Превращает исключение упавшего источника новостей в {@link UpstreamException}.
     *
     * @param cause исключение подзадачи
     * @return исключение для {@code join()} вложенного scope
     */
    private static UpstreamException asNewsFailure(Throwable cause) {
        return cause instanceof UpstreamException upstream
                ? upstream
                : new UpstreamException("news", String.valueOf(cause.getMessage()), cause);
    }
}
