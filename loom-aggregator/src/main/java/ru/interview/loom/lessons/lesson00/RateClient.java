package ru.interview.loom.lessons.lesson00;

import java.util.Map;

/**
 * Клиент сервиса тарифов для задания 4. Реализацию пишет тест, менять интерфейс не нужно.
 */
public interface RateClient {

    /**
     * Запрашивает тарифы по сети. Ключ карты — план, например {@code "standard"}. Значение — цена доставки.
     *
     * @return карта план → цена
     */
    Map<String, Integer> fetchRates();
}
