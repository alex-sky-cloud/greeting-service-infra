package com.example.multiimpl.generics.config;

import com.example.multiimpl.generics.domain.OrderCancelled;
import com.example.multiimpl.generics.domain.OrderCreated;
import com.example.multiimpl.generics.service.ConfirmationEmailHandler;
import com.example.multiimpl.generics.service.DomainEventHandler;
import com.example.multiimpl.generics.service.StockReleaseHandler;
import com.example.multiimpl.generics.service.StockReservationHandler;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Собирает обработчики событий заказа в два списка: по одному на тип события.
 *
 * <p>Оба bean имеют тип {@code List<DomainEventHandler<...>>}. Отличает их только параметр типа,
 * поэтому контейнер внедряет каждый список по generic-типу, без {@code @Qualifier}.
 */
@Configuration
public class OrderEventConfiguration {

    /**
     * @return обработчики события {@link OrderCreated}
     */
    @Bean
    public List<DomainEventHandler<OrderCreated>> orderCreatedHandlers() {
        // Сборка множественной реализации: все обработчики создания заказа
        return List.of(
                new StockReservationHandler(),
                new ConfirmationEmailHandler());
    }

    /**
     * @return обработчики события {@link OrderCancelled}
     */
    @Bean
    public List<DomainEventHandler<OrderCancelled>> orderCancelledHandlers() {
        // Сборка множественной реализации: все обработчики отмены заказа
        return List.of(new StockReleaseHandler());
    }
}
