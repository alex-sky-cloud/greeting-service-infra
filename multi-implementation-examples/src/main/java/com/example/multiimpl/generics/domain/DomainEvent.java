package com.example.multiimpl.generics.domain;

/**
 * Общий тип событий заказа: {@link OrderCreated} и {@link OrderCancelled}.
 */
public sealed interface DomainEvent permits OrderCreated, OrderCancelled {

    /**
     * @return номер заказа, к которому относится событие
     */
    String orderId();
}
