package ru.interview.loom.stub;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Данные, которые «возвращают» заглушки: курсы, цены акций, заголовки новостей, цены криптовалют.
 */
@Component
public class StubMarketData {

    private static final Map<String, BigDecimal> RATES = Map.of(
            "BYN", new BigDecimal("3.25"), "EUR", new BigDecimal("0.92"), "RUB", new BigDecimal("96.50"));
    private static final Map<String, BigDecimal> PRICES = Map.of(
            "AAPL", new BigDecimal("230.10"), "MSFT", new BigDecimal("415.20"), "NVDA", new BigDecimal("135.40"));
    private static final Map<String, String> HEADLINES = Map.of(
            "reuters", "%s: выручка выше прогноза",
            "bloomberg", "%s: аналитики повысили целевую цену",
            "interfax", "%s: объём торгов вырос");

    /**
     * Создаёт справочник; Spring вызывает конструктор сам.
     */
    public StubMarketData() {
    }

    /**
     * Курс валюты к доллару.
     *
     * @param currency код валюты
     * @return курс; для неизвестной валюты — {@code 1}
     */
    public BigDecimal rate(String currency) {
        return RATES.getOrDefault(currency, BigDecimal.ONE);
    }

    /**
     * Цена акции в долларах.
     *
     * @param ticker тикер
     * @return цена; для неизвестного тикера — {@code 100.00}
     */
    public BigDecimal stockPrice(String ticker) {
        return PRICES.getOrDefault(ticker, new BigDecimal("100.00"));
    }

    /**
     * Заголовок новости источника о тикере.
     *
     * @param source имя источника
     * @param ticker тикер
     * @return заголовок; для неизвестного источника — «без новостей»
     */
    public String headline(String source, String ticker) {
        return HEADLINES.getOrDefault(source, "%s: без новостей").formatted(ticker);
    }

    /**
     * Цена криптовалюты в долларах.
     *
     * @param symbol символ, например {@code BTC}
     * @return {@code 97000.00} для {@code BTC}, иначе {@code 3500.00}
     */
    public BigDecimal cryptoPrice(String symbol) {
        return "BTC".equals(symbol) ? new BigDecimal("97000.00") : new BigDecimal("3500.00");
    }
}
