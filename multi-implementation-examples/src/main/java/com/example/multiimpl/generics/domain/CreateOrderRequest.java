package com.example.multiimpl.generics.domain;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/**
 * Запрос на создание заказа.
 *
 * @param customerEmail почта покупателя
 * @param productCode   код товара, например {@code "BOOK-1"}
 * @param quantity      количество
 */
public record CreateOrderRequest(
        @Email
        String customerEmail,

        @NotBlank
        String productCode,

        @Positive
        int quantity) {
}
