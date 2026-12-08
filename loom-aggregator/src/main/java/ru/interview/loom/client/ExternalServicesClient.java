package ru.interview.loom.client;

import java.time.Duration;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.ScenarioOptions;

/**
 * HTTP-клиент внешних сервисов на {@link RestClient}.
 *
 * <p>Вызовы <b>блокирующие</b>: поток ждёт ответа. На виртуальном потоке это дёшево —
 * при ожидании ввода-вывода виртуальный поток снимается с потока-носителя (unmount),
 * и носитель обслуживает другие задачи. Поэтому реактивный клиент здесь не нужен.</p>
 *
 * <p>Сценарий ({@link ScenarioOptions}) превращается в параметры заглушки:
 * {@code delayMs} — задержка ответа, {@code fail=true} — ответить ошибкой 503.</p>
 *
 * <p>Класс только описывает запросы к сервисам. Адрес заглушек и сам {@link RestClient} даёт
 * {@link StubRestClientProvider}, задержку в сценарии выбирает {@link StubDelayPolicy},
 * ошибки HTTP переводит {@link UpstreamErrors}. Сервисы отчёта видят клиент через узкие
 * интерфейсы {@link CurrencyRateSource}, {@link StockQuoteSource} и {@link NewsSource}.</p>
 */
@Component
public class ExternalServicesClient implements CurrencyRateSource, StockQuoteSource, NewsSource {

    private final StubRestClientProvider restClientProvider;
    private final StubDelayPolicy delayPolicy;
    private final StubProperties stubProperties;

    /**
     * Создаёт клиент.
     *
     * @param restClientProvider поставщик {@link RestClient} с адресом заглушек
     * @param delayPolicy        выбор задержки по сценарию
     * @param stubProperties     настройки заглушек
     */
    public ExternalServicesClient(StubRestClientProvider restClientProvider,
                                  StubDelayPolicy delayPolicy,
                                  StubProperties stubProperties) {
        this.restClientProvider = restClientProvider;
        this.delayPolicy = delayPolicy;
        this.stubProperties = stubProperties;
    }

    /**
     * Запрашивает курс валюты у основного сервиса.
     *
     * @param currency код валюты
     * @param scenario сценарий запроса
     * @return курс к доллару
     * @throws UpstreamException если сервис ответил ошибкой
     */
    @Override
    public CurrencyRate currencyRate(String currency, ScenarioOptions scenario) {
        Duration delay = delayPolicy.delayFor("currency", stubProperties.currencyDelay(), scenario);
        return currencyRate(currency, "main", delay, scenario.fails("currency"));
    }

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
    @Override
    public CurrencyRate currencyRate(String currency, String mirror, Duration delay, boolean fail) {
        return restClientProvider.client().get()
                .uri("/stub/currency/{currency}?mirror={mirror}&delayMs={delay}&fail={fail}",
                        currency, mirror, delay.toMillis(), fail)
                .retrieve()
                .onStatus(HttpStatusCode::isError, UpstreamErrors.failWith("currency", "курс " + mirror))
                .body(CurrencyRate.class);
    }

    /**
     * Запрашивает котировку на бирже.
     *
     * @param ticker   тикер
     * @param scenario сценарий запроса
     * @return котировка в USD
     * @throws UpstreamException если биржа ответила ошибкой (503 — сбой, 429 — перегрузка)
     */
    @Override
    public StockQuote stockQuote(String ticker, ScenarioOptions scenario) {
        Duration delay = delayPolicy.delayFor("stock", stubProperties.stockDelay(), scenario);
        // TODO Задание 4: не больше stub.stock-max-concurrent одновременных запросов (Semaphore)
        return restClientProvider.client().get()
                .uri("/stub/stock/{ticker}?delayMs={delay}&fail={fail}", ticker, delay.toMillis(), scenario.fails("stock"))
                .retrieve()
                .onStatus(HttpStatusCode::isError, UpstreamErrors.failWith("stock", "биржа"))
                .body(StockQuote.class);
    }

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
    @Override
    public NewsItem news(String source, Duration delay, String ticker, ScenarioOptions scenario) {
        Duration effectiveDelay = delayPolicy.delayFor(source, delay, scenario);
        return restClientProvider.client().get()
                .uri("/stub/news/{source}?ticker={ticker}&delayMs={delay}&fail={fail}",
                        source, ticker, effectiveDelay.toMillis(), scenario.fails(source))
                .retrieve()
                .onStatus(HttpStatusCode::isError, UpstreamErrors.failWith("news", "новости " + source))
                .body(NewsItem.class);
    }

    // TODO Задание 1: метод cryptoQuote(String symbol, ScenarioOptions scenario) -> GET /stub/crypto/{symbol}
}
