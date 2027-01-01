package com.example.lifecycle.practice.currency;

/**
 * Валюта справочника из конспекта шага 7.
 */
public class Currency {

    private final String code;

    /**
     * @param code код валюты, например {@code RUB}
     */
    public Currency(String code) {
        this.code = code;
    }

    /**
     * @return код валюты
     */
    public String getCode() {
        return code;
    }
}
