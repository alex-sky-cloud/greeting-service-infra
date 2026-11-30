package com.example.multiimpl.supports.domain;

import java.math.BigDecimal;

/**
 * Стоимость доставки.
 *
 * @param calculatorName имя калькулятора, который посчитал цену, например {@code "domestic"}
 * @param price          цена доставки
 */
public record ShippingQuote(String calculatorName, BigDecimal price) {
}
