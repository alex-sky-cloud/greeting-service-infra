package com.example.multiimpl.generics.controller;

import com.example.multiimpl.generics.domain.CreateOrderRequest;
import com.example.multiimpl.generics.domain.OrderProcessingResult;
import com.example.multiimpl.generics.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-вход примера {@code generics}. Контроллер не знает, какие обработчики событий есть.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    /**
     * @param orderService сервис заказов
     */
    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * Создаёт заказ.
     *
     * @param request тело запроса, например
     *                {@code {"customerEmail":"anna@example.com","productCode":"BOOK-1","quantity":2}}
     * @return номер заказа и действия обработчиков
     */
    @PostMapping
    public OrderProcessingResult create(@Valid @RequestBody CreateOrderRequest request) {
        return orderService.createOrder(request);
    }

    /**
     * Отменяет заказ.
     *
     * @param orderId номер заказа
     * @param reason  причина отмены
     * @return номер заказа и действия обработчиков
     */
    @PostMapping("/{orderId}/cancellation")
    public OrderProcessingResult cancel(@PathVariable String orderId,
                                        @RequestParam(defaultValue = "customer request") String reason) {
        return orderService.cancelOrder(orderId, reason);
    }
}
