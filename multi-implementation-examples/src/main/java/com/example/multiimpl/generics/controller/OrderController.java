package com.example.multiimpl.generics.controller;

import com.example.multiimpl.generics.domain.CreateOrderRequest;
import com.example.multiimpl.generics.service.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Принимает запросы на создание и отмену заказа и передаёт их в сервис.
 */
@RestController
public class OrderController {

    private final OrderService orderService;

    /**
     * @param orderService сервис заказов
     */
    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * @param request данные заказа
     * @return действия обработчиков
     */
    @PostMapping("/api/orders")
    public List<String> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        return orderService.createOrder(request);
    }

    /**
     * @param orderId номер заказа
     * @param reason  причина отмены
     * @return действия обработчиков
     */
    @PostMapping("/api/orders/{orderId}/cancellation")
    public List<String> cancelOrder(@PathVariable String orderId, @RequestParam String reason) {
        return orderService.cancelOrder(orderId, reason);
    }
}
