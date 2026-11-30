package com.example.multiimpl.fallback.controller;

import com.example.multiimpl.fallback.domain.AllGatewaysUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Превращает ошибки примера {@code ordered} в HTTP-ответы. Действует только для
 * {@link PaymentController}, чтобы примеры не влияли друг на друга.
 */
@RestControllerAdvice(assignableTypes = PaymentController.class)
public class PaymentExceptionHandler {

    /**
     * @param exception все шлюзы недоступны
     * @return ответ {@code 503 Service Unavailable}
     */
    @ExceptionHandler(AllGatewaysUnavailableException.class)
    public ProblemDetail handleAllGatewaysUnavailable(AllGatewaysUnavailableException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }
}
