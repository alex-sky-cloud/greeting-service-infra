package ru.interview.loom.report;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;
import java.util.concurrent.ThreadFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.interview.loom.client.CurrencyRateSource;
import ru.interview.loom.client.StockQuoteSource;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.config.AggregatorProperties;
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
 *
 * <p>Здесь только внешний scope. Вложенный scope новостей — {@link StructuredNewsLoader},
 * перевод ошибки {@code join()} в ответ — {@link ScopeFailureTranslator}.</p>
 */
@Service
public class StructuredReportService {

    private static final Logger log = LoggerFactory.getLogger(StructuredReportService.class);

    // Именованные виртуальные потоки: в логах видно report-N и news-N вместо пустого имени
    // (фабрика news-N — в StructuredNewsLoader)
    private static final ThreadFactory REPORT_THREADS = Thread.ofVirtual().name("report-", 0).factory();

    private final CurrencyRateSource currencyRateSource;
    private final StockQuoteSource stockQuoteSource;
    private final StructuredNewsLoader newsLoader;
    private final SubtaskTracker tracker;
    private final ReportAssembler assembler;
    private final ScopeFailureTranslator failureTranslator;
    private final AggregatorProperties aggregatorProperties;

    /**
     * Создаёт сервис.
     *
     * @param currencyRateSource   источник курса валют
     * @param stockQuoteSource     источник котировок
     * @param newsLoader           загрузка новостей во вложенном scope
     * @param tracker              лог и счётчики подзадач
     * @param assembler            сборщик отчёта
     * @param failureTranslator    перевод ошибки {@code join()} в исключение приложения
     * @param aggregatorProperties настройки агрегатора (таймаут)
     */
    public StructuredReportService(CurrencyRateSource currencyRateSource, StockQuoteSource stockQuoteSource,
                                   StructuredNewsLoader newsLoader, SubtaskTracker tracker, ReportAssembler assembler,
                                   ScopeFailureTranslator failureTranslator,
                                   AggregatorProperties aggregatorProperties) {
        this.currencyRateSource = currencyRateSource;
        this.stockQuoteSource = stockQuoteSource;
        this.newsLoader = newsLoader;
        this.tracker = tracker;
        this.assembler = assembler;
        this.failureTranslator = failureTranslator;
        this.aggregatorProperties = aggregatorProperties;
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
                    () -> tracker.track("currency", clock, () -> currencyRateSource.currencyRate(currency, scenario)));
            Subtask<StockQuote> quoteTask = scope.fork(
                    () -> tracker.track("stock", clock, () -> stockQuoteSource.stockQuote(ticker, scenario)));
            Subtask<List<NewsItem>> newsTask = scope.fork(
                    () -> tracker.track("news", clock, () -> newsLoader.loadNews(ticker, scenario, clock)));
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
            throw failureTranslator.translate(failure);
        }
    }
}
