package com.example.multiimpl.registry.domain;

import java.math.BigDecimal;

/**
 * Одна строка отчёта о продажах.
 *
 * @param productCode код товара, например {@code "BOOK-1"}
 * @param quantity    сколько штук продано
 * @param revenue     выручка по товару
 */
public record SalesRow(String productCode, int quantity, BigDecimal revenue) {
}
