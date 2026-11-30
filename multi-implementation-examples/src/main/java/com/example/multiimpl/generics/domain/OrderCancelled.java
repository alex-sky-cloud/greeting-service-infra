package com.example.multiimpl.generics.domain;

/**
 * Событие "заказ отменён".
 *
 * @param orderId номер заказа
 * @param reason  причина отмены, например {@code "customer request"}
 */
public record OrderCancelled(String orderId, String reason) implements DomainEvent {
}
