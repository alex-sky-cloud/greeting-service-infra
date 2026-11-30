package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.OrderCreated;
import org.springframework.stereotype.Component;

/**
 * Резервирует товар на складе, когда заказ создан.
 *
 * <p>Класс реализует {@code DomainEventHandler<OrderCreated>}. Spring читает параметр
 * {@code OrderCreated} из объявления класса при сканировании.
 * Обработчик не зависит от других обработчиков, поэтому порядок вызова не важен.
 */
@Component
public class StockReservationHandler implements DomainEventHandler<OrderCreated> {

    /**
     * {@inheritDoc}
     */
    @Override
    public String handle(OrderCreated event) {
        return "stock reserved: " + event.productCode() + " x" + event.quantity();
    }
}
