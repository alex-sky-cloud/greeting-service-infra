package com.example.lifecycle.practice.currency;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Учебный клиент курсов: без HTTP, чтобы {@link CurrencyRateProvider} стартовал локально.
 */
@Component
public class StubRatesClient {

    /**
     * Курсы к рублю.
     *
     * @return код валюты и курс
     */
    public Map<String, BigDecimal> fetchRates() {
        return Map.of("USD", new BigDecimal("90"));
    }
}
