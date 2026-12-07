package ru.interview.loom.stub;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.RequestContext;
import ru.interview.loom.support.ThreadLog;

/**
 * Заглушки внешних сервисов: курс валют, биржа, новости, криптовалюта.
 *
 * <p>Каждый эндпоинт принимает {@code delayMs} (задержка ответа) и {@code fail}
 * (ответить {@code 503}). Обработчик спит в {@code Thread.sleep} — на виртуальном потоке
 * Tomcat это не занимает поток ОС.</p>
 *
 * <p>Биржа выдерживает не больше {@code stub.stock-max-concurrent} одновременных
 * запросов, лишние получают {@code 429 Too Many Requests} (для задания 4).</p>
 */
@RestController
@RequestMapping("/stub")
public class StubController {

    private static final Logger log = LoggerFactory.getLogger(StubController.class);

    private static final Map<String, BigDecimal> RATES = Map.of(
            "BYN", new BigDecimal("3.25"), "EUR", new BigDecimal("0.92"), "RUB", new BigDecimal("96.50"));
    private static final Map<String, BigDecimal> PRICES = Map.of(
            "AAPL", new BigDecimal("230.10"), "MSFT", new BigDecimal("415.20"), "NVDA", new BigDecimal("135.40"));
    private static final Map<String, String> HEADLINES = Map.of(
            "reuters", "%s: выручка выше прогноза",
            "bloomberg", "%s: аналитики повысили целевую цену",
            "interfax", "%s: объём торгов вырос");

    private final StubProperties stubProperties;
    private final StubJournal journal;
    private final AtomicInteger stockInFlight = new AtomicInteger();

    /**
     * Создаёт заглушки.
     *
     * @param stubProperties настройки заглушек
     * @param journal        журнал входящих запросов
     */
    public StubController(StubProperties stubProperties, StubJournal journal) {
        this.stubProperties = stubProperties;
        this.journal = journal;
    }

    /**
     * Курс валюты к доллару.
     *
     * @param currency  код валюты
     * @param mirror    имя зеркала, которое «отвечает»
     * @param delayMs   задержка ответа
     * @param fail      ответить ли {@code 503}
     * @param requestId заголовок {@code X-Request-Id}
     * @return курс
     * @throws InterruptedException если поток прервали во время задержки
     */
    @GetMapping("/currency/{currency}")
    public CurrencyRate currency(@PathVariable String currency,
                                 @RequestParam(defaultValue = "main") String mirror,
                                 @RequestParam(defaultValue = "0") long delayMs,
                                 @RequestParam(defaultValue = "false") boolean fail,
                                 @RequestHeader(value = RequestContext.REQUEST_ID_HEADER, required = false) String requestId)
            throws InterruptedException {
        emulate("currency:" + mirror, delayMs, fail, requestId);
        return new CurrencyRate(currency, RATES.getOrDefault(currency, BigDecimal.ONE), mirror);
    }

    /**
     * Котировка акции.
     *
     * @param ticker    тикер
     * @param delayMs   задержка ответа
     * @param fail      ответить ли {@code 503}
     * @param requestId заголовок {@code X-Request-Id}
     * @return котировка
     * @throws InterruptedException если поток прервали во время задержки
     */
    @GetMapping("/stock/{ticker}")
    public StockQuote stock(@PathVariable String ticker,
                            @RequestParam(defaultValue = "0") long delayMs,
                            @RequestParam(defaultValue = "false") boolean fail,
                            @RequestHeader(value = RequestContext.REQUEST_ID_HEADER, required = false) String requestId)
            throws InterruptedException {
        int inFlight = stockInFlight.incrementAndGet();
        try {
            if (inFlight > stubProperties.stockMaxConcurrent()) {
                log.warn("stub stock: {} одновременных запросов при лимите {} -> 429",
                        inFlight, stubProperties.stockMaxConcurrent());
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "биржа перегружена");
            }
            emulate("stock", delayMs, fail, requestId);
            return new StockQuote(ticker, PRICES.getOrDefault(ticker, new BigDecimal("100.00")));
        } finally {
            stockInFlight.decrementAndGet();
        }
    }

    /**
     * Новость из одного источника.
     *
     * @param source    имя источника
     * @param ticker    тикер
     * @param delayMs   задержка ответа
     * @param fail      ответить ли {@code 503}
     * @param requestId заголовок {@code X-Request-Id}
     * @return новость
     * @throws InterruptedException если поток прервали во время задержки
     */
    @GetMapping("/news/{source}")
    public NewsItem news(@PathVariable String source,
                         @RequestParam(defaultValue = "AAPL") String ticker,
                         @RequestParam(defaultValue = "0") long delayMs,
                         @RequestParam(defaultValue = "false") boolean fail,
                         @RequestHeader(value = RequestContext.REQUEST_ID_HEADER, required = false) String requestId)
            throws InterruptedException {
        emulate("news:" + source, delayMs, fail, requestId);
        return new NewsItem(source, HEADLINES.getOrDefault(source, "%s: без новостей").formatted(ticker));
    }

    /**
     * Цена криптовалюты в долларах (для задания 1).
     *
     * @param symbol    символ, например {@code BTC}
     * @param delayMs   задержка ответа
     * @param fail      ответить ли {@code 503}
     * @param requestId заголовок {@code X-Request-Id}
     * @return JSON вида {@code {"symbol":"BTC","priceUsd":97000.00}}
     * @throws InterruptedException если поток прервали во время задержки
     */
    @GetMapping("/crypto/{symbol}")
    public Map<String, Object> crypto(@PathVariable String symbol,
                                      @RequestParam(defaultValue = "0") long delayMs,
                                      @RequestParam(defaultValue = "false") boolean fail,
                                      @RequestHeader(value = RequestContext.REQUEST_ID_HEADER, required = false) String requestId)
            throws InterruptedException {
        emulate("crypto", delayMs, fail, requestId);
        BigDecimal price = "BTC".equals(symbol) ? new BigDecimal("97000.00") : new BigDecimal("3500.00");
        return Map.of("symbol", symbol, "priceUsd", price);
    }

    /**
     * Записи журнала по идентификатору запроса (для проверки задания 5).
     *
     * @param requestId идентификатор
     * @return список вызовов заглушек с этим идентификатором
     */
    @GetMapping("/journal")
    public List<StubJournal.Entry> journal(@RequestParam String requestId) {
        return journal.findByRequestId(requestId);
    }

    /**
     * Общая логика заглушки: записать в журнал, подождать, при необходимости упасть.
     *
     * @param service   имя сервиса для журнала и лога
     * @param delayMs   задержка
     * @param fail      ответить ли {@code 503}
     * @param requestId идентификатор запроса из заголовка
     * @throws InterruptedException если поток прервали во время задержки
     */
    private void emulate(String service, long delayMs, boolean fail, String requestId) throws InterruptedException {
        RequestClock clock = RequestClock.start();
        journal.record(service, requestId);
        // Thread.sleep на виртуальном потоке не держит поток ОС: носитель свободен
        Thread.sleep(delayMs);
        if (fail) {
            ThreadLog.warn(log, clock, "stub " + service + ": отвечаю 503");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, service + " недоступен");
        }
        ThreadLog.info(log, clock, "stub " + service + ": отвечаю 200");
    }
}
