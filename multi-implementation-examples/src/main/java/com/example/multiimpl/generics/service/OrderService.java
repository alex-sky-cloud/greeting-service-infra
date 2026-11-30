package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.CreateOrderRequest;
import com.example.multiimpl.generics.domain.DomainEvent;
import com.example.multiimpl.generics.domain.OrderCancelled;
import com.example.multiimpl.generics.domain.OrderCreated;
import com.example.multiimpl.generics.domain.OrderProcessingResult;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Бизнес-логика заказов: создаёт и отменяет заказ, затем вызывает обработчики события.
 *
 * <p>Приём: в конструктор приходят два списка одного интерфейса {@link DomainEventHandler},
 * но с разными параметрами типа. Какую реализацию в какой список положить, решает
 * IoC-контейнер по generic-типу. {@code @Qualifier} для этого не нужен.
 */
@Service
public class OrderService {

    private static final String ORDER_ID_PREFIX = "order-";

    private final List<DomainEventHandler<OrderCreated>> createdHandlers;

    private final List<DomainEventHandler<OrderCancelled>> cancelledHandlers;

    /**
     * @param createdHandlers   только обработчики {@code OrderCreated}:
     *                          {@link StockReservationHandler}, {@link ConfirmationEmailHandler}.
     *                          Обработчики независимы друг от друга, порядок вызова не важен
     * @param cancelledHandlers только обработчики {@code OrderCancelled}: {@link StockReleaseHandler}
     */
    public OrderService(List<DomainEventHandler<OrderCreated>> createdHandlers,
                        List<DomainEventHandler<OrderCancelled>> cancelledHandlers) {
        // Выбор реализаций сделал контейнер: каждый список содержит только обработчики своего события
        this.createdHandlers = List.copyOf(createdHandlers);
        this.cancelledHandlers = List.copyOf(cancelledHandlers);
    }

    /**
     * Создаёт заказ и вызывает все обработчики {@link OrderCreated}.
     *
     * @param request данные заказа
     * @return номер заказа и действия обработчиков
     */
    public OrderProcessingResult createOrder(CreateOrderRequest request) {
        String orderId = ORDER_ID_PREFIX + UUID.randomUUID();
        OrderCreated event = new OrderCreated(orderId, request.customerEmail(), request.productCode(),
                request.quantity());

        return dispatch(event, createdHandlers);
    }

    /**
     * Отменяет заказ и вызывает все обработчики {@link OrderCancelled}.
     *
     * @param orderId номер заказа
     * @param reason  причина отмены
     * @return номер заказа и действия обработчиков
     */
    public OrderProcessingResult cancelOrder(String orderId, String reason) {
        OrderCancelled event = new OrderCancelled(orderId, reason);

        return dispatch(event, cancelledHandlers);
    }

    /**
     * Вызывает обработчики по очереди и собирает их результаты.
     *
     * @param event    событие
     * @param handlers обработчики именно этого типа события
     * @param <E>      тип события
     * @return номер заказа и действия обработчиков
     */
    private <E extends DomainEvent> OrderProcessingResult dispatch(E event, List<DomainEventHandler<E>> handlers) {
        List<String> actions = handlers.stream()
                .map(handler -> handler.handle(event))
                .toList();

        return new OrderProcessingResult(event.orderId(), actions);
    }
}
