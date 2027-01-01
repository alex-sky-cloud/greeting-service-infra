package com.example.lifecycle.practice.payment;

import com.example.lifecycle.practice.order.Order;

import com.example.lifecycle.jfr.bean.BeanSteps;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Реестр способов оплаты.
 *
 * <ul>
 *     <li>на шаге 7 {@code PaymentStrategyRegistry.registerStrategies()} с {@code @PostConstruct}
 *     раскладывает внедрённый список по типу оплаты;</li>
 *     <li>без стратегии для {@link PaymentType#CARD} приложение не стартует;</li>
 *     <li>чтобы добавить новый тип оплаты, этот класс не меняйте: константа в {@link PaymentType}
 *     и новый класс-{@link PaymentStrategy}.</li>
 * </ul>
 */
@Component
public class PaymentStrategyRegistry {

    // Контейнер передаёт все реализации PaymentStrategy списком.
    private final List<PaymentStrategy> strategies;

    // Поиск идёт по типу оплаты, поэтому нужен EnumMap, а не исходный список.
    private final Map<PaymentType, PaymentStrategy> strategiesByType = new EnumMap<>(PaymentType.class);

    /**
     * Принимает все реализации способа оплаты.
     *
     * <ul>
     *     <li>параметр {@code strategies} — место, где контейнер собирает реализации;</li>
     *     <li>тип элемента списка — {@link PaymentStrategy};</li>
     *     <li>контейнер ищет все bean этого типа и передаёт их списком;</li>
     *     <li>класс список не заполняет и {@code @Order} не использует.</li>
     * </ul>
     *
     * @param strategies все bean, которые реализуют {@link PaymentStrategy}
     */
    public PaymentStrategyRegistry(List<PaymentStrategy> strategies) {

        // Контейнер уже собрал все bean типа PaymentStrategy.
        // Класс список не заполняет сам.
        this.strategies = strategies;

        System.out.println("[startup] конструктор PaymentStrategyRegistry получил List<PaymentStrategy>.");

        for (PaymentStrategy strategy : strategies) {

            System.out.println("[startup] собран  beanClass=" + strategy.getClass().getName()
                    + "  paymentType=" + strategy.getPaymentType());
        }
    }

    /**
     * Копирует список в карту по типу оплаты.
     */
    @PostConstruct
    public void registerStrategies() {

        for (PaymentStrategy strategy : strategies) {

            strategiesByType.put(strategy.getPaymentType(), strategy);
        }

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
