package com.example.lifecycle.practice;

import com.example.lifecycle.jfr.BeanSteps;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Реестр способов оплаты.
 *
 * <p>На шаге 7 {@code @PostConstruct} раскладывает внедрённый список по типу оплаты.
 * Без стратегии для {@link PaymentType#CARD} приложение не стартует.</p>
 */
@Component
public class PaymentStrategyRegistry {

    // Все стратегии оплаты, внедрённые списком
    private final List<PaymentStrategy> strategies;

    // Стратегия для каждого типа оплаты
    private final Map<PaymentType, PaymentStrategy> strategiesByType = new EnumMap<>(PaymentType.class);

    /**
     * Spring подставляет все bean, которые реализуют {@link PaymentStrategy}.
     *
     * @param strategies все реализации способа оплаты
     */
    public PaymentStrategyRegistry(List<PaymentStrategy> strategies) {
        this.strategies = strategies;
    }

    /**
     * Копирует список в карту по типу оплаты.
     */
    @PostConstruct
    public void registerStrategies() {
        // Раскладываем стратегии по типу оплаты
        for (PaymentStrategy strategy : strategies) {
            strategiesByType.put(strategy.getPaymentType(), strategy);
        }

        // Без стратегии для карт приложение не должно стартовать
        if (!strategiesByType.containsKey(PaymentType.CARD)) {
            throw new IllegalStateException("Нет стратегии оплаты для типа CARD");
        }

        BeanSteps.commit("paymentStrategyRegistry", getClass(), "postConstruct",
                "types=" + strategiesByType.keySet());
    }

    /**
     * Стратегия для указанного типа оплаты.
     *
     * @param paymentType тип оплаты
     * @return стратегия этого типа или {@code null}, если её нет
     */
    public PaymentStrategy getStrategy(PaymentType paymentType) {
        return strategiesByType.get(paymentType);
    }
}
