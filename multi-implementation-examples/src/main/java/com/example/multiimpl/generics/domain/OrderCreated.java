package com.example.multiimpl.generics.domain;

/**
 * Событие "заказ создан".
 *
 * @param orderId       номер заказа
 * @param customerEmail адрес покупателя, например {@code "anna@example.com"}
 * @param productCode   код товара, например {@code "BOOK-1"}
 * @param quantity      количество
 */
public record OrderCreated(String orderId, String customerEmail, String productCode, int quantity)
        implements DomainEvent {
}
