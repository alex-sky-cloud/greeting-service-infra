package com.example.multiimpl.fallback.controller;

import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;
import com.example.multiimpl.fallback.service.PaymentService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-вход примера {@code fallback}. Контроллер только принимает запрос и вызывает сервис.
 * О шлюзах и их приоритете он ничего не знает.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * @param paymentService сервис оплаты
     */
    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /**
     * Оплачивает заказ.
     *
     * @param request тело запроса, например {@code {"orderId":"order-42","amount":1500}}
     * @return результат оплаты
     */
    @PostMapping
    public PaymentResult pay(@Valid @RequestBody PaymentRequest request) {
        return paymentService.pay(request);
    }

    /**
     * @return порядок, в котором сервис пробует шлюзы
     */
    @GetMapping("/gateways")
    public List<String> gateways() {
        return paymentService.gatewayNamesByPriority();
    }
}
