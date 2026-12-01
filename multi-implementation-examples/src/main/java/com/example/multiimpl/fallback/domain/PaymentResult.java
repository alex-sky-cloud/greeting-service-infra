package com.example.multiimpl.fallback.domain;

/**
 * Результат оплаты.
 *
 * @param orderId     номер заказа
 * @param gatewayName шлюз, который провёл платёж, например {@code "stripe"}
 */
public record PaymentResult(String orderId, String gatewayName) {
}
