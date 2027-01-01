package com.example.lifecycle.practice.currency;

import com.example.lifecycle.jfr.bean.BeanSteps;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Справочник валют из конспекта шага 7.
 *
 * <ul>
 *     <li>{@code CurrencyDirectory.load()} с {@code @PostConstruct} ходит в {@link CurrencyRepository}
 *     через уже готовый proxy;</li>
 *     <li>на сам {@code CurrencyDirectory.load()} аннотация {@code @Transactional} не нужна.</li>
 * </ul>
 */
@Component
public class CurrencyDirectory {

    private final CurrencyRepository currencyRepository;

    private final Map<String, Currency> currenciesByCode = new HashMap<>();

    /**
     * @param currencyRepository репозиторий, который уже прошёл жизненный цикл
     */
    public CurrencyDirectory(CurrencyRepository currencyRepository) {
        this.currencyRepository = currencyRepository;
        BeanSteps.commit("currencyDirectory", getClass(), "constructor",
                "CurrencyRepository type=" + currencyRepository.getClass().getSimpleName());
    }

    /**
     * Шаг 7: заполняет {@code currenciesByCode} ответом репозитория.
     */
    @PostConstruct
    public void load() {
        for (Currency currency : currencyRepository.findAll()) {
            currenciesByCode.put(currency.getCode(), currency);
        }
        BeanSteps.commit("currencyDirectory", getClass(), "postConstruct",
                "codes=" + currenciesByCode.keySet());
    }

    /**
     * Валюта по коду после загрузки справочника.
     *
     * @param code код валюты
     * @return валюта или {@code null}
     */
    public Currency getByCode(String code) {
        return currenciesByCode.get(code);
    }
}
