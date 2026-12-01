package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.OrderCreated;

/**
 * Отправляет покупателю письмо, когда заказ создан.
 */
public class ConfirmationEmailHandler implements DomainEventHandler<OrderCreated> {

    /**
     * {@inheritDoc}
     */
    @Override
    public String handle(OrderCreated event) {
        return "confirmation sent to " + event.customerEmail();
    }
}
