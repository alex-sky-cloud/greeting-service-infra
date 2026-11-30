package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.OrderCancelled;

/**
 * Возвращает зарезервированный товар на склад, когда заказ отменён.
 *
 * <p>На классе нет {@code @Component}: bean создаёт {@code @Bean}-метод в
 * {@code OrderEventConfiguration}. Так пример показывает, что generic-тип работает
 * и для bean из конфигурации, если метод объявляет точный тип возврата.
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
