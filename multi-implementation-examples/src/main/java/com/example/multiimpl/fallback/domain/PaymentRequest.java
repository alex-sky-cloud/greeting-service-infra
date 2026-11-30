package com.example.multiimpl.fallback.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Запрос на оплату заказа.
 *
 * @param orderId номер заказа, например {@code "order-42"}
 * @param amount  сумма к списанию, например {@code 1500.00}
 */
public record PaymentRequest(
        @NotBlank
        String orderId,

        @Positive
        BigDecimal amount) {
}
