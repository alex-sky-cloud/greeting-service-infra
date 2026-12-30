package com.example.lifecycle.practice;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Справочник валют из конспекта шага 7.
 *
 * <p>Жизненный цикл этого bean контейнер завершает до {@link CurrencyDirectory},
 * поэтому к {@code @PostConstruct} справочника здесь уже есть proxy.</p>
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
