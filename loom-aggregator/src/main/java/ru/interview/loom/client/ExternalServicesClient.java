package ru.interview.loom.client;

import java.time.Duration;
import org.springframework.core.env.Environment;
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
 */
@Component
public class ExternalServicesClient {

    private final RestClient.Builder restClientBuilder;
    private final StubProperties stubProperties;
    private final Environment environment;
    private volatile RestClient restClient;

    /**
     * Создаёт клиент.
     *
     * @param restClientBuilder билдер, автоматически настроенный Spring Boot
     * @param stubProperties    настройки заглушек
     * @param environment       окружение: из него берётся фактический порт сервера
     */
    public ExternalServicesClient(RestClient.Builder restClientBuilder,
                                  StubProperties stubProperties,
                                  Environment environment) {
        this.restClientBuilder = restClientBuilder;
        this.stubProperties = stubProperties;
        this.environment = environment;
    }

    /**
     * Запрашивает курс валюты у основного сервиса.
     *
     * @param currency код валюты
     * @param scenario сценарий запроса
     * @return курс к доллару
     * @throws UpstreamException если сервис ответил ошибкой
     */
    public CurrencyRate currencyRate(String currency, ScenarioOptions scenario) {
        Duration delay = scenario.isSlow("currency") ? stubProperties.slowDelay() : stubProperties.currencyDelay();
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
    public CurrencyRate currencyRate(String currency, String mirror, Duration delay, boolean fail) {
        return client().get()
                .uri("/stub/currency/{currency}?mirror={mirror}&delayMs={delay}&fail={fail}",
                        currency, mirror, delay.toMillis(), fail)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new UpstreamException("currency", "курс " + mirror + ": HTTP " + response.getStatusCode().value());
                })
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
    public StockQuote stockQuote(String ticker, ScenarioOptions scenario) {
        Duration delay = scenario.isSlow("stock") ? stubProperties.slowDelay() : stubProperties.stockDelay();
        // TODO Задание 4: не больше stub.stock-max-concurrent одновременных запросов (Semaphore)
        return client().get()
                .uri("/stub/stock/{ticker}?delayMs={delay}&fail={fail}", ticker, delay.toMillis(), scenario.fails("stock"))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new UpstreamException("stock", "биржа: HTTP " + response.getStatusCode().value());
                })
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
    public NewsItem news(String source, Duration delay, String ticker, ScenarioOptions scenario) {
        Duration effectiveDelay = scenario.isSlow(source) ? stubProperties.slowDelay() : delay;
        return client().get()
                .uri("/stub/news/{source}?ticker={ticker}&delayMs={delay}&fail={fail}",
                        source, ticker, effectiveDelay.toMillis(), scenario.fails(source))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new UpstreamException("news", "новости " + source + ": HTTP " + response.getStatusCode().value());
                })
                .body(NewsItem.class);
    }

    // TODO Задание 1: метод cryptoQuote(String symbol, ScenarioOptions scenario) -> GET /stub/crypto/{symbol}

    /**
     * Лениво создаёт {@link RestClient} с адресом заглушек.
     *
     * <p>Лениво — потому что при {@code server.port=0} (тесты) фактический порт известен
     * только после старта сервера: Spring Boot кладёт его в свойство {@code local.server.port}.</p>
     *
     * @return готовый клиент
     */
    private RestClient client() {
        RestClient current = restClient;
        if (current == null) {
            String baseUrl = stubProperties.baseUrl();
            if (baseUrl == null || baseUrl.isBlank()) {
                baseUrl = "http://localhost:" + environment.getProperty("local.server.port",
                        environment.getProperty("server.port", "8080"));
            }
            current = restClientBuilder.baseUrl(baseUrl).build();
            restClient = current;
        }
        return current;
    }
}
