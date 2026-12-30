package com.example.lifecycle.practice;

/**
 * Способ оплаты.
 *
 * <p>Интерфейс один, реализаций несколько. Контейнер собирает все bean этого типа
 * в {@code List<PaymentStrategy>} и передаёт список в {@link PaymentStrategyRegistry}.
 * Какая реализация за какой тип отвечает, говорит {@link #getPaymentType()}.</p>
 *
 * <p>Чтобы добавить новый тип оплаты, этот интерфейс не меняйте: константа в {@link PaymentType}
 * и новый класс с этим интерфейсом.</p>
 */
public interface PaymentStrategy {

    /**
     * Тип оплаты, который обрабатывает эта стратегия.
     *
     * <p>Новый тип — новая константа {@link PaymentType} и новый класс, не правка существующих реализаций.</p>
     *
     * @return константа enum
     */
    PaymentType getPaymentType();
}
