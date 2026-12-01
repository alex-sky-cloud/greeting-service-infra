package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.OrderCreated;

/**
 * Резервирует товар, когда заказ создан.
 */
public class StockReservationHandler implements DomainEventHandler<OrderCreated> {

    /**
     * {@inheritDoc}
     */
    @Override
    public String handle(OrderCreated event) {
        return "stock reserved: " + event.productCode() + " x" + event.quantity();
    }
}
