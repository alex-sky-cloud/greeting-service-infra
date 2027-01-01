package com.example.lifecycle.practice.payment;

/**
 * Способ оплаты.
 *
 * <ul>
 *     <li>интерфейс один, реализаций несколько;</li>
 *     <li>контейнер собирает все bean этого типа в {@code List<PaymentStrategy>} и передаёт список в {@link PaymentStrategyRegistry};</li>
 *     <li>какая реализация за какой тип отвечает, говорит метод {@link #getPaymentType()};</li>
 *     <li>чтобы добавить новый тип оплаты, этот интерфейс не меняйте: константа в {@link PaymentType}
 *     и новый класс с этим интерфейсом.</li>
 * </ul>
 */
public interface PaymentStrategy {

    /**
     * Тип оплаты, который обрабатывает эта стратегия.
     *
     * <ul>
     *     <li>новый тип — новая константа {@link PaymentType} и новый класс, не правка существующих реализаций.</li>
     * </ul>
     *
     * @return константа enum
     */
    PaymentType getPaymentType();
}
