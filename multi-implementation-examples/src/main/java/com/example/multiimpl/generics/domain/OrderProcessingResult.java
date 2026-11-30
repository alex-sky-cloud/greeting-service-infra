package com.example.multiimpl.generics.domain;

import java.util.List;

/**
 * Что сделали обработчики события.
 *
 * @param orderId номер заказа
 * @param actions действия обработчиков, например
 *                {@code ["stock reserved: BOOK-1 x2", "confirmation sent to anna@example.com"]}
 */
public record OrderProcessingResult(String orderId, List<String> actions) {
}
