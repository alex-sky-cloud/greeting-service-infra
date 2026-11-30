package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.domain.Parcel;
import java.math.BigDecimal;

/**
 * Контракт калькулятора доставки. Реализации: {@link FreightShippingCalculator},
 * {@link DomesticShippingCalculator}, {@link InternationalShippingCalculator}.
 *
 * <p>Приём "реализация сама говорит, подходит ли она". Сервис не знает правил выбора:
 * он спрашивает у каждой реализации {@link #supports(Parcel)}. Так же устроены
 * {@code HttpMessageConverter} и {@code HandlerMethodArgumentResolver} в самом Spring MVC.
 */
public interface ShippingCalculator {

    /**
     * @return имя калькулятора, например {@code "domestic"}
     */
    String name();

    /**
     * Проверяет, умеет ли калькулятор считать доставку для этой посылки.
     *
     * @param parcel посылка
     * @return {@code true}, если калькулятор берётся за расчёт
     */
    boolean supports(Parcel parcel);

    /**
     * Считает цену. Сервис вызывает метод только после {@code supports(parcel) == true}.
     *
     * @param parcel посылка
     * @return цена доставки
     */
    BigDecimal calculate(Parcel parcel);
}
