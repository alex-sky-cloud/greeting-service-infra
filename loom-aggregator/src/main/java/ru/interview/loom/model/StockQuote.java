package ru.interview.loom.model;

import java.math.BigDecimal;

/**
 * Котировка акции с биржи в долларах.
 *
 * @param ticker   тикер, например {@code AAPL}
 * @param priceUsd цена в USD
 */
public record StockQuote(String ticker, BigDecimal priceUsd) {
}
