package com.example.multiimpl.fallback.controller;

import com.example.multiimpl.fallback.domain.GatewayUnavailableException;
import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;
import com.example.multiimpl.fallback.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Принимает запрос на оплату и передаёт его в сервис.
 */
@RestController
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * @param paymentService сервис оплаты
     */
    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /**
     * @param request тело запроса, например {@code {"orderId":"order-42","amount":1500}}
     * @return результат оплаты
     */
    @PostMapping("/api/payments")
    public PaymentResult pay(@Valid @RequestBody PaymentRequest request) {
        return paymentService.pay(request);
    }

    /**
     * Отвечает статусом 503, если недоступны все шлюзы.
     *
     * @param exception исключение сервиса
     * @return текст ошибки
     */
    @ExceptionHandler(GatewayUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public String handleUnavailable(GatewayUnavailableException exception) {
        return exception.getMessage();
    }
}
