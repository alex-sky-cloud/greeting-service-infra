package com.example.multiimpl.generics.config;

import com.example.multiimpl.generics.domain.OrderCancelled;
import com.example.multiimpl.generics.service.DomainEventHandler;
import com.example.multiimpl.generics.service.StockReleaseHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Конфигурация примера {@code generics}.
 */
@Configuration
public class OrderEventConfiguration {

    /**
     * Регистрирует обработчик отмены заказа.
     *
     * <p>Тип возврата {@code DomainEventHandler<OrderCancelled>} обязателен. До создания
     * объекта Spring знает о bean только то, что объявлено в сигнатуре метода. Если вернуть
     * сырой {@code DomainEventHandler}, Spring не сможет сопоставить bean с
     * {@code List<DomainEventHandler<OrderCancelled>>}.
     *
     * @return обработчик события {@link OrderCancelled}
     */
    @Bean
    public DomainEventHandler<OrderCancelled> stockReleaseHandler() {
        return new StockReleaseHandler();
    }
}
