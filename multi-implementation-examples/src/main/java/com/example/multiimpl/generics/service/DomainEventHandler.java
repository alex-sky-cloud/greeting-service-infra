package com.example.multiimpl.generics.service;

import com.example.multiimpl.generics.domain.DomainEvent;

/**
 * Контракт обработчика события. Тип события задаёт параметр {@code E}.
 *
 * <p>Приём "generic-тип как квалификатор": реализации отличаются параметром типа,
 * например {@code DomainEventHandler<OrderCreated>} и {@code DomainEventHandler<OrderCancelled>}.
 * Spring учитывает этот параметр при внедрении. В {@code List<DomainEventHandler<OrderCreated>>}
 * попадут только обработчики {@code OrderCreated}, хотя все обработчики реализуют
 * один интерфейс.
 *
 * @param <E> тип события, который умеет обрабатывать реализация
 */
public interface DomainEventHandler<E extends DomainEvent> {

    /**
     * Обрабатывает событие.
     *
     * @param event событие
     * @return описание выполненного действия, например {@code "stock reserved: BOOK-1 x2"}
     */
    String handle(E event);
}
