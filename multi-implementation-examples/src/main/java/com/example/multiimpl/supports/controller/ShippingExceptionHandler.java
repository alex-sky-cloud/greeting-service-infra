package com.example.multiimpl.supports.controller;

import com.example.multiimpl.supports.domain.NoShippingCalculatorException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Превращает ошибки примера {@code supports} в HTTP-ответы. Действует только для
 * {@link ShippingController}.
 */
@RestControllerAdvice(assignableTypes = ShippingController.class)
public class ShippingExceptionHandler {

    /**
     * @param exception ни один калькулятор не подошёл
     * @return ответ {@code 422 Unprocessable Entity}
     */
    @ExceptionHandler(NoShippingCalculatorException.class)
    public ProblemDetail handleNoCalculator(NoShippingCalculatorException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, exception.getMessage());
    }
}
