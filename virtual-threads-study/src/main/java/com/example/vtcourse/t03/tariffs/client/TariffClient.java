package com.example.vtcourse.t03.tariffs.client;

import com.example.vtcourse.common.CallStats;
import com.example.vtcourse.common.Slow;

import java.util.Map;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Клиент сервиса тарифов. Один запрос тарифов по сети блокирует поток на 300 мс.
 */
public class TariffClient {

    private static final long FETCH_MILLIS = 300;

    private final CallStats stats = new CallStats();

    /** Тарифы: план, например {@code "standard"}, и цена доставки в рублях. */
    public Map<String, Integer> fetchRates() throws InterruptedException {
        Slow.call(stats, FETCH_MILLIS);
        return Map.of("standard", 100, "premium", 250);
    }

    public CallStats stats() {
        return stats;
    }
}
