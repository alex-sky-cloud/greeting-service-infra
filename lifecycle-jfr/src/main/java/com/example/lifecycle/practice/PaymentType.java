package com.example.lifecycle.practice;

/**
 * Тип способа оплаты.
 *
 * <p>Чтобы добавить новый тип оплаты, {@link PaymentStrategyRegistry} не меняйте.</p>
 *
 * <ol>
 *     <li>добавьте константу в этот enum;</li>
 *     <li>создайте новый класс, который реализует {@link PaymentStrategy} и из {@code getPaymentType()}
 *     возвращает эту константу.</li>
 * </ol>
 */
public enum PaymentType {

    /**
     * Оплата картой.
     */
    CARD,

    /**
     * Оплата через СБП.
     */
    SBP
}
