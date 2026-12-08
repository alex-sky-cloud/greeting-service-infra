package ru.interview.loom.stub;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.RequestContext;

/**
 * Заглушки внешних сервисов: курс валют, биржа, новости, криптовалюта.
 *
 * <p>Каждый эндпоинт принимает {@code delayMs} (задержка ответа) и {@code fail}
 * (ответить {@code 503}). Обработчик спит в {@code Thread.sleep} — на виртуальном потоке
 * Tomcat это не занимает поток ОС.</p>
 *
 * <p>Биржа выдерживает не больше {@code stub.stock-max-concurrent} одновременных
 * запросов, лишние получают {@code 429 Too Many Requests} (для задания 4).</p>
 *
 * <p>Контроллер только принимает запросы. Задержку и {@code 503} делает {@link StubLatencyEmulator},
 * предел биржи — {@link StockLoadLimiter}, данные ответов — {@link StubMarketData},
 * журнал отдаёт {@link StubJournalController}.</p>
 */
@RestController
@RequestMapping("/stub")
public class StubController {

    private final StubLatencyEmulator emulator;
    private final StockLoadLimiter stockLoadLimiter;
    private final StubMarketData marketData;

    /**
     * Создаёт заглушки.
     *
     * @param emulator         задержка ответа и ответ {@code 503}
     * @param stockLoadLimiter предел одновременных запросов к бирже
     * @param marketData       данные ответов
     */
    public StubController(StubLatencyEmulator emulator, StockLoadLimiter stockLoadLimiter,
                          StubMarketData marketData) {
        this.emulator = emulator;
        this.stockLoadLimiter = stockLoadLimiter;
        this.marketData = marketData;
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
        emulator.emulate("currency:" + mirror, delayMs, fail, requestId);
        return new CurrencyRate(currency, marketData.rate(currency), mirror);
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
        stockLoadLimiter.enter();
        try {
            emulator.emulate("stock", delayMs, fail, requestId);
            return new StockQuote(ticker, marketData.stockPrice(ticker));
        } finally {
            stockLoadLimiter.leave();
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
        emulator.emulate("news:" + source, delayMs, fail, requestId);
        return new NewsItem(source, marketData.headline(source, ticker));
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
        emulator.emulate("crypto", delayMs, fail, requestId);
        BigDecimal price = marketData.cryptoPrice(symbol);
        return Map.of("symbol", symbol, "priceUsd", price);
    }
}
