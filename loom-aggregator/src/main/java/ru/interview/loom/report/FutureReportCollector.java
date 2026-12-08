package ru.interview.loom.report;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ru.interview.loom.client.CurrencyRateSource;
import ru.interview.loom.client.NewsSource;
import ru.interview.loom.client.StockQuoteSource;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.model.ClientReport;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ScenarioOptions;
import ru.interview.loom.support.ThreadLog;

/**
 * Сбор отчёта на {@link Future} в переданном executor: {@code submit()} всех вызовов
 * и {@code get()} по очереди.
 *
 * <p>Какой executor и когда его закрывать, решает {@link FutureReportService}.</p>
 */
@Component
public class FutureReportCollector {

    // Категория лога — FutureReportService: строки в консоли те же, что до выделения класса
    private static final Logger log = LoggerFactory.getLogger(FutureReportService.class);

    private final CurrencyRateSource currencyRateSource;
    private final StockQuoteSource stockQuoteSource;
    private final NewsSource newsSource;
    private final SubtaskTracker tracker;
    private final ReportAssembler assembler;
    private final StubProperties stubProperties;

    /**
     * Создаёт сборщик.
     *
     * @param currencyRateSource источник курса валют
     * @param stockQuoteSource   источник котировок
     * @param newsSource         источник новостей
     * @param tracker            лог и счётчики подзадач
     * @param assembler          сборщик отчёта
     * @param stubProperties     настройки заглушек (список источников новостей)
     */
    public FutureReportCollector(CurrencyRateSource currencyRateSource, StockQuoteSource stockQuoteSource,
                                 NewsSource newsSource, SubtaskTracker tracker, ReportAssembler assembler,
                                 StubProperties stubProperties) {
        this.currencyRateSource = currencyRateSource;
        this.stockQuoteSource = stockQuoteSource;
        this.newsSource = newsSource;
        this.tracker = tracker;
        this.assembler = assembler;
        this.stubProperties = stubProperties;
    }

    /**
     * Запускает задачи и по очереди ждёт их результаты.
     *
     * @param executor executor с виртуальными потоками
     * @param ticker   тикер
     * @param currency валюта
     * @param scenario сценарий
     * @param clock    секундомер запроса
     * @param mode     имя режима для отчёта
     * @return отчёт
     * @throws InterruptedException если прервали поток-обработчик
     */
    public ClientReport collect(ExecutorService executor, String ticker, String currency, ScenarioOptions scenario,
                                RequestClock clock, String mode) throws InterruptedException {
        Thread owner = Thread.currentThread();
        // submit() тоже запускает задачу в новом виртуальном потоке, но связи между задачами нет
        Future<CurrencyRate> rateFuture = executor.submit(
                () -> tracker.track("currency", clock, () -> currencyRateSource.currencyRate(currency, scenario)));
        Future<StockQuote> quoteFuture = executor.submit(
                () -> tracker.track("stock", clock, () -> stockQuoteSource.stockQuote(ticker, scenario)));
        List<Future<NewsItem>> newsFutures = new ArrayList<>();
        for (StubProperties.Endpoint source : stubProperties.newsSources()) {
            newsFutures.add(executor.submit(() -> tracker.track("news:" + source.name(), clock,
                    () -> newsSource.news(source.name(), source.delay(), ticker, scenario))));
        }
        ThreadLog.info(log, clock, mode + ": задачи запущены, жду get() по очереди");
        try {
            // get() по очереди: о сбое биржи узнаём, только когда дойдём до quoteFuture
            CurrencyRate rate = rateFuture.get();
            StockQuote quote = quoteFuture.get();
            List<NewsItem> news = new ArrayList<>();
            for (Future<NewsItem> newsFuture : newsFutures) {
                news.add(newsFuture.get());
            }
            return assembler.assemble(quote, rate, List.copyOf(news), mode, clock,
                    ThreadLog.describe(), owner.isVirtual());
        } catch (ExecutionException failure) {
            // Остальные Future никто не отменил: они продолжают работать
            ThreadLog.warn(log, clock, mode + ": сбой -> " + failure.getCause().getMessage()
                    + "; остальные задачи продолжают работать");
            throw failure.getCause() instanceof UpstreamException upstream
                    ? upstream
                    : new UpstreamException("unknown", String.valueOf(failure.getMessage()), failure);
        }
    }
}
