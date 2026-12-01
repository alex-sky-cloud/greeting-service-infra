package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.OrderCancelled;

/**
 * Возвращает товар на склад, когда заказ отменён.
 */
public class StockReleaseHandler implements DomainEventHandler<OrderCancelled> {

    /**
     * {@inheritDoc}
     */
    @Override
    public String handle(OrderCancelled event) {
        return "stock released for " + event.orderId() + " (" + event.reason() + ")";
    }
}
