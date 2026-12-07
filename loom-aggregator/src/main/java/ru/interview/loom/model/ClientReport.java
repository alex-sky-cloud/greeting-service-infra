package ru.interview.loom.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Агрегированный ответ клиенту, собранный из результатов подзадач.
 *
 * <p>Поля заполняются из {@code Subtask.get()} после {@code join()}: каждый
 * {@code Subtask<T>} возвращает свой тип ({@link CurrencyRate}, {@link StockQuote},
 * {@code List<NewsItem>}), из которого достаются нужные поля.</p>
 *
 * @param ticker          тикер
 * @param priceUsd        цена в USD (из {@link StockQuote})
 * @param currency        валюта клиента (из {@link CurrencyRate})
 * @param rate            курс к доллару
 * @param priceInCurrency цена в валюте клиента: {@code priceUsd × rate}
 * @param news            новости из всех источников
 * @param mode            как собран отчёт: {@code structured}, {@code futures-wait}, {@code futures-leak}
 * @param elapsedMs       сколько миллисекунд заняла сборка
 * @param handlerThread   поток, обработавший HTTP-запрос
 * @param handlerVirtual  виртуальный ли этот поток
 */
public record ClientReport(
        String ticker,
        BigDecimal priceUsd,
        String currency,
        BigDecimal rate,
        BigDecimal priceInCurrency,
        List<NewsItem> news,
        String mode,
        long elapsedMs,
        String handlerThread,
        boolean handlerVirtual) {
}
