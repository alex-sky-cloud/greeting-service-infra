package com.example.lifecycle.practice.payment;

/**
 * Тип способа оплаты.
 *
 * <ul>
 *     <li>чтобы добавить новый тип оплаты, пользовательский класс {@link PaymentStrategyRegistry} не меняйте.</li>
 * </ul>
 *
 * <ol>
 *     <li>добавьте константу в этот enum;</li>
 *     <li>создайте новый класс, который реализует {@link PaymentStrategy} и из {@code PaymentStrategy.getPaymentType()}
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
