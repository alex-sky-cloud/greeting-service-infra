package com.example.lifecycle.practice.currency;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Справочник валют из конспекта шага 7.
 *
 * <ul>
 *     <li>жизненный цикл этого bean контейнер завершает до {@link CurrencyDirectory};</li>
 *     <li>к {@code CurrencyDirectory.load()} с {@code @PostConstruct} здесь уже есть proxy.</li>
 * </ul>
 */
@Repository
public class CurrencyRepository {

    /**
     * Все валюты. Список учебный, без таблицы.
     *
     * @return валюты справочника
     */
    @Transactional(readOnly = true)
    public List<Currency> findAll() {
        return List.of(new Currency("RUB"), new Currency("USD"));
    }
}
