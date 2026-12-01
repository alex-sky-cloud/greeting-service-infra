package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;

/**
 * Контракт калькулятора доставки. Реализации: {@link FreightShippingCalculator},
 * {@link DomesticShippingCalculator}, {@link InternationalShippingCalculator}.
 */
public interface ShippingCalculator {

    /**
     * @param parcel посылка
     * @return {@code true}, если этот калькулятор берётся за посылку
     */
    boolean supports(Parcel parcel);

    /**
     * @param parcel посылка
     * @return цена доставки
     */
    ShippingQuote calculate(Parcel parcel);
}
