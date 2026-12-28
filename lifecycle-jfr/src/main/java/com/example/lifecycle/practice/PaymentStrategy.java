package com.example.lifecycle.practice;

/**
 * Способ оплаты.
 *
 * <p>Каждая реализация — отдельный bean. Spring собирает их в {@code List<PaymentStrategy>}.</p>
 */
public interface PaymentStrategy {

    /**
     * Тип оплаты, который обрабатывает эта стратегия.
     *
     * @return тип оплаты
     */
    PaymentType getPaymentType();
}
