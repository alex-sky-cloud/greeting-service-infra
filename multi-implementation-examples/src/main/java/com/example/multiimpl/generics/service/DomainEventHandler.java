package com.example.multiimpl.generics.service;

/**
 * Контракт обработчика события. Параметр типа {@code E} — событие, которое обрабатывает реализация.
 *
 * @param <E> тип события, например {@code OrderCreated}
 */
public interface DomainEventHandler<E> {

    /**
     * @param event событие
     * @return описание выполненного действия
     */
    String handle(E event);
}
