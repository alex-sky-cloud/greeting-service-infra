package ru.interview.loom.model;

import java.math.BigDecimal;

/**
 * Курс валюты: сколько единиц {@code currency} дают за 1 USD.
 *
 * @param currency код валюты, например {@code BYN}
 * @param rate     курс к доллару
 * @param source   кто ответил: {@code main} или имя зеркала
 */
public record CurrencyRate(String currency, BigDecimal rate, String source) {
}
