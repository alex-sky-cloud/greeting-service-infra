package com.example.multiimpl.generics.domain;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/**
 * Запрос на создание заказа.
 *
 * @param customerEmail адрес покупателя
 * @param productCode   код товара
 * @param quantity      количество
 */
public record CreateOrderRequest(
        @Email
        @NotBlank
        String customerEmail,

        @NotBlank
        String productCode,

        @Positive
        int quantity) {
}
