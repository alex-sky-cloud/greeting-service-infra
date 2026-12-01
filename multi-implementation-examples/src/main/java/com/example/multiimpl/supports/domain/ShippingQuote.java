package com.example.multiimpl.supports.domain;

import java.math.BigDecimal;

/**
 * Цена доставки.
 *
 * @param calculatorName калькулятор, который посчитал цену, например {@code "domestic"}
 * @param price          цена доставки
 */
public record ShippingQuote(String calculatorName, BigDecimal price) {
}
