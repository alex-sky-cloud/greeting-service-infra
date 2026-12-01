package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.CreateOrderRequest;
import com.example.multiimpl.generics.domain.OrderCancelled;
import com.example.multiimpl.generics.domain.OrderCreated;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Создаёт и отменяет заказ и вызывает обработчики события. Оба списка обработчиков сервис
 * получает готовыми из {@code OrderEventConfiguration}.
 */
@Service
public class OrderService {

    private final List<DomainEventHandler<OrderCreated>> createdHandlers;

    private final List<DomainEventHandler<OrderCancelled>> cancelledHandlers;

    /**
     * Контейнер выбирает bean-список по параметру типа {@code OrderCreated} или {@code OrderCancelled}.
     *
     * @param createdHandlers   bean {@code orderCreatedHandlers}
     * @param cancelledHandlers bean {@code orderCancelledHandlers}
     */
    public OrderService(List<DomainEventHandler<OrderCreated>> createdHandlers,
                        List<DomainEventHandler<OrderCancelled>> cancelledHandlers) {
        this.createdHandlers = createdHandlers;
        this.cancelledHandlers = cancelledHandlers;
    }

    /**
     * @param request данные заказа
     * @return действия обработчиков
     */
    public List<String> createOrder(CreateOrderRequest request) {
        OrderCreated event = new OrderCreated("order-" + UUID.randomUUID(), request.customerEmail(),
                request.productCode(), request.quantity());

        // Использование множественной реализации: событие получает каждый обработчик списка
        return createdHandlers.stream()
                .map(handler -> handler.handle(event))
                .toList();
    }

    /**
     * @param orderId номер заказа
     * @param reason  причина отмены
     * @return действия обработчиков
     */
    public List<String> cancelOrder(String orderId, String reason) {
        OrderCancelled event = new OrderCancelled(orderId, reason);

        // Использование множественной реализации: событие получает каждый обработчик списка
        return cancelledHandlers.stream()
                .map(handler -> handler.handle(event))
                .toList();
    }
}
