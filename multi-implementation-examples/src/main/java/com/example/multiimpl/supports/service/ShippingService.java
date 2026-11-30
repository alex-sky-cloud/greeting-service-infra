package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.domain.NoShippingCalculatorException;
import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Бизнес-логика доставки: выбирает калькулятор для посылки и считает цену.
 *
 * <p>Приём: Spring внедряет {@code List<ShippingCalculator>} со всеми реализациями.
 * Сервис спрашивает у каждого калькулятора {@code supports(parcel)} и берёт тот,
 * который ответил {@code true}. Правила калькуляторов не пересекаются, поэтому
 * порядок элементов в списке не важен. Чтобы добавить новый способ доставки,
 * достаточно добавить новый {@code @Component}: код сервиса не меняется.
 */
@Service
public class ShippingService {

    private final List<ShippingCalculator> calculators;

    /**
     * @param calculators все bean типа {@link ShippingCalculator}, которые нашёл контейнер:
     *                    freight, domestic, international
     */
    public ShippingService(List<ShippingCalculator> calculators) {
        this.calculators = List.copyOf(calculators);
    }

    /**
     * Считает стоимость доставки посылки.
     *
     * @param parcel посылка
     * @return цена и имя калькулятора, который её посчитал
     * @throws NoShippingCalculatorException если ни один калькулятор не подошёл
     * @throws IllegalStateException         если подошли сразу несколько калькуляторов:
     *                                       правила реализаций пересекаются, это ошибка в коде
     */
    public ShippingQuote quote(Parcel parcel) {
        // Выбор реализации: каждый калькулятор сам отвечает supports(parcel)
        List<ShippingCalculator> suitableCalculators = calculators.stream()
                .filter(candidate -> candidate.supports(parcel))
                .toList();

        if (suitableCalculators.isEmpty()) {
            throw new NoShippingCalculatorException(parcel);
        }

        // Ровно одна реализация должна взяться за посылку, иначе результат зависел бы от порядка бинов
        if (suitableCalculators.size() > 1) {
            throw new IllegalStateException("Several calculators support " + parcel + ": "
                    + suitableCalculators.stream().map(ShippingCalculator::name).toList());
        }

        ShippingCalculator calculator = suitableCalculators.getFirst();
        BigDecimal price = calculator.calculate(parcel);

        return new ShippingQuote(calculator.name(), price);
    }
}
