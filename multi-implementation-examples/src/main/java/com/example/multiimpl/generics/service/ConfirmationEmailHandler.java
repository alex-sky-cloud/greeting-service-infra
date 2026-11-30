package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.OrderCreated;
import org.springframework.stereotype.Component;

/**
 * Отправляет покупателю письмо о том, что заказ создан.
 */
@Component
public class ConfirmationEmailHandler implements DomainEventHandler<OrderCreated> {

    /**
     * {@inheritDoc}
     */
    @Override
    public String handle(OrderCreated event) {
        return "confirmation sent to " + event.customerEmail();
    }
}
