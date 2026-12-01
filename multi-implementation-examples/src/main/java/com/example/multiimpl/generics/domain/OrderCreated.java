package com.example.multiimpl.generics.domain;

/**
 * Событие "заказ создан".
 *
 * @param orderId       номер заказа
 * @param customerEmail почта покупателя
 * @param productCode   код товара
 * @param quantity      количество
 */
public record OrderCreated(String orderId, String customerEmail, String productCode, int quantity) {
}
