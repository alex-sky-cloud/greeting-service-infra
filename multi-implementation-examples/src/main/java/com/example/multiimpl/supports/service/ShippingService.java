package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Считает цену доставки. Список калькуляторов сервис получает готовым
 * из {@code ShippingCalculatorConfiguration}.
 */
@Service
public class ShippingService {

    private final List<ShippingCalculator> calculators;

    /**
     * @param calculators bean-список из {@code ShippingCalculatorConfiguration}
     */
    public ShippingService(List<ShippingCalculator> calculators) {
        this.calculators = calculators;
    }

    /**
     * @param parcel посылка
     * @return цена и имя калькулятора, который её посчитал
     */
    public ShippingQuote quote(Parcel parcel) {
        // Использование множественной реализации: берём первый калькулятор, который ответил supports == true
        ShippingCalculator calculator = calculators.stream()
                .filter(candidate -> candidate.supports(parcel))
                .findFirst()
                .orElseThrow();

        return calculator.calculate(parcel);
    }
}
