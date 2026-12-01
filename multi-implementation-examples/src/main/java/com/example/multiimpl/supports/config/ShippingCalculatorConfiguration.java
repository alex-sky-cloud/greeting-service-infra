package com.example.multiimpl.supports.config;

import com.example.multiimpl.supports.service.DomesticShippingCalculator;
import com.example.multiimpl.supports.service.FreightShippingCalculator;
import com.example.multiimpl.supports.service.InternationalShippingCalculator;
import com.example.multiimpl.supports.service.ShippingCalculator;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Собирает калькуляторы доставки в список в порядке проверки.
 */
@Configuration
public class ShippingCalculatorConfiguration {

    /**
     * Регистрирует bean {@code List<ShippingCalculator>}.
     *
     * @return калькуляторы в порядке проверки: грузовой, по России, за границу
     */
    @Bean
    public List<ShippingCalculator> shippingCalculators() {
        // Сборка множественной реализации: сервис спросит supports у калькуляторов в этом порядке
        return List.of(
                new FreightShippingCalculator(),
                new DomesticShippingCalculator(),
                new InternationalShippingCalculator());
    }
}
