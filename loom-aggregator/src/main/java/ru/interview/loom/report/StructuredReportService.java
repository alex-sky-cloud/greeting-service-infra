package ru.interview.loom.report;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.CancelledByTimeoutException;
import java.util.concurrent.StructuredTaskScope.Joiner;
import java.util.concurrent.StructuredTaskScope.Subtask;
import java.util.concurrent.ThreadFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.interview.loom.client.ExternalServicesClient;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.config.AggregatorProperties;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.model.ClientReport;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ScenarioOptions;
import ru.interview.loom.support.ThreadLog;

/**
 * Сборка отчёта на {@link StructuredTaskScope} (Java 27, JEP 533, preview).
 *
 * <p>Как устроено:</p>
 * <ul>
 *   <li>Поток-обработчик запроса открывает scope и становится его <b>владельцем</b>.</li>
 *   <li>{@code fork()} запускает каждый вызов внешнего сервиса в новом виртуальном потоке.</li>
 *   <li>{@code join()} ждёт все подзадачи разом. Если одна упала — scope отменяет
 *   остальные (interrupt), если истёк таймаут — тоже.</li>
 *   <li>{@code close()} в try-with-resources не выпускает управление, пока не завершатся
 *   все потоки scope: утечки потоков нет по построению.</li>
 * </ul>
 * <p>Новости грузятся во <b>вложенном</b> scope: подзадача «новости» сама открывает scope
 * на три источника. Получается дерево задач; отмена внешнего scope доходит до листьев.</p>
 */
@Service
public class StructuredReportService {

    private static final Logger log = LoggerFactory.getLogger(StructuredReportService.class);

    // Именованные виртуальные потоки: в логах видно report-N и news-N вместо пустого имени
    private static final ThreadFactory REPORT_THREADS = Thread.ofVirtual().name("report-", 0).factory();
    private static final ThreadFactory NEWS_THREADS = Thread.ofVirtual().name("news-", 0).factory();

    private final ExternalServicesClient client;
    private final SubtaskTracker tracker;
    private final ReportAssembler assembler;
    private final AggregatorProperties aggregatorProperties;
    private final StubProperties stubProperties;

    /**
     * Создаёт сервис.
     *
     * @param client               HTTP-клиент внешних сервисов
     * @param tracker              лог и счётчики подзадач
     * @param assembler            сборщик отчёта
     * @param aggregatorProperties настройки агрегатора (таймаут)
     * @param stubProperties       настройки заглушек (список источников новостей)
     */
    public StructuredReportService(ExternalServicesClient client, SubtaskTracker tracker, ReportAssembler assembler,
                                   AggregatorProperties aggregatorProperties, StubProperties stubProperties) {
        this.client = client;
        this.tracker = tracker;
        this.assembler = assembler;
        this.aggregatorProperties = aggregatorProperties;
        this.stubProperties = stubProperties;
    }

    /**
     * Собирает отчёт из трёх внешних сервисов параллельно.
     *
     * <p>Время ответа равно времени самого медленного сервиса, а не сумме. При сбое
     * любого сервиса ответ приходит сразу, остальные вызовы отменяются. При превышении
     * {@code aggregator.timeout} отменяется всё.</p>
     *
     * @param ticker   тикер акции
     * @param currency валюта клиента
     * @param scenario сценарий (какие сервисы падают или тормозят)
     * @return отчёт
     * @throws InterruptedException   если прервали сам поток-обработчик
     * @throws UpstreamException      если упал внешний сервис ({@code 502})
     * @throws ReportTimeoutException если истёк общий таймаут ({@code 504})
     */
    public ClientReport buildReport(String ticker, String currency, ScenarioOptions scenario)
            throws InterruptedException {
        RequestClock clock = RequestClock.start();
        Thread owner = Thread.currentThread();
        ThreadLog.info(log, clock, "scope: открываю, таймаут " + aggregatorProperties.timeout().toMillis() + " мс");
        // open(UnaryOperator): joiner по умолчанию — ждать успеха всех, при первом сбое отменить scope
        // try-with-resources: close() дождётся завершения всех потоков scope даже при исключении
        try (var scope = StructuredTaskScope.open(configuration -> configuration
                .withName("report-" + ticker)
                .withThreadFactory(REPORT_THREADS)
                .withTimeout(aggregatorProperties.timeout()))) {

            // fork() не блокирует: сразу возвращает Subtask и запускает лямбду в новом виртуальном потоке
            Subtask<CurrencyRate> rateTask = scope.fork(
                    () -> tracker.track("currency", clock, () -> client.currencyRate(currency, scenario)));
            Subtask<StockQuote> quoteTask = scope.fork(
                    () -> tracker.track("stock", clock, () -> client.stockQuote(ticker, scenario)));
            Subtask<List<NewsItem>> newsTask = scope.fork(
                    () -> tracker.track("news", clock, () -> loadNews(ticker, scenario, clock)));
            // TODO Задание 1: четвёртая подзадача — криптовалюта (параметр crypto)

            ThreadLog.info(log, clock, "scope: 3 подзадачи запущены, владелец ждёт в join()");
            // join() блокирует только владельца; виртуальный поток при этом отпускает носитель
            // При сбое подзадачи или таймауте join() бросает ExecutionException с причиной
            scope.join();

            // get() разрешён только после join(): до него результат не гарантирован (IllegalStateException)
            CurrencyRate rate = rateTask.get();
            StockQuote quote = quoteTask.get();
            List<NewsItem> news = newsTask.get();
            ThreadLog.info(log, clock, "scope: все подзадачи успешны, собираю ответ");
            return assembler.assemble(quote, rate, news, "structured", clock,
                    ThreadLog.describe(), owner.isVirtual());
        } catch (ExecutionException failure) {
            // Сюда попадаем уже после close(): все потоки scope гарантированно завершены
            ThreadLog.warn(log, clock, "scope: закрыт с ошибкой -> " + failure.getCause());
            throw translate(failure);
        }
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
    private List<NewsItem> loadNews(String ticker, ScenarioOptions scenario, RequestClock clock)
            throws InterruptedException {
        // Вложенный scope: подзадача «news» сама становится владельцем — получается дерево
        try (var newsScope = StructuredTaskScope.open(
                Joiner.<NewsItem, UpstreamException>allSuccessfulOrThrow(StructuredReportService::asNewsFailure),
                configuration -> configuration.withName("news-" + ticker).withThreadFactory(NEWS_THREADS))) {
            for (StubProperties.Endpoint source : stubProperties.newsSources()) {
                newsScope.fork(() -> tracker.track("news:" + source.name(), clock,
                        () -> client.news(source.name(), source.delay(), ticker, scenario)));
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

    /**
     * Превращает {@code ExecutionException} из {@code join()} в исключение приложения.
     *
     * <p>Причина ({@code getCause()}) — исключение первой упавшей подзадачи или
     * {@link CancelledByTimeoutException}, если сработал таймаут.</p>
     *
     * @param failure исключение из {@code join()}
     * @return исключение для обработчика ошибок
     */
    private RuntimeException translate(ExecutionException failure) {
        return switch (failure.getCause()) {
            case CancelledByTimeoutException timeout ->
                    new ReportTimeoutException(aggregatorProperties.timeout(), timeout);
            case UpstreamException upstream -> upstream;
            case null, default -> new UpstreamException("unknown", String.valueOf(failure.getMessage()), failure);
        };
    }
}
