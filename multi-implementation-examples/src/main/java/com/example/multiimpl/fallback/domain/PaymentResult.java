package com.example.multiimpl.fallback.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * Результат оплаты.
 *
 * @param orderId          номер оплаченного заказа
 * @param amount           списанная сумма
 * @param gatewayName      имя шлюза, который провёл платёж, например {@code "paypal"}
 * @param transactionId    номер транзакции в шлюзе
 * @param skippedGateways  шлюзы, которые сервис пропустил, потому что они были недоступны
 */
public record PaymentResult(
        String orderId,
        BigDecimal amount,
        String gatewayName,
        String transactionId,
        List<String> skippedGateways) {
}
