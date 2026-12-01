package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;
import java.math.BigDecimal;

/**
 * Доставка за границу. В списке из {@code ShippingCalculatorConfiguration} стоит последней
 * и берёт все посылки, которые не взяли калькуляторы выше.
 */
public class InternationalShippingCalculator implements ShippingCalculator {

    private static final BigDecimal PRICE_PER_KG = new BigDecimal("400");

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean supports(Parcel parcel) {
        return true;
    }

    /**
     * Цена = вес × 400.
     */
    @Override
    public ShippingQuote calculate(Parcel parcel) {
        return new ShippingQuote("international", parcel.weightKg().multiply(PRICE_PER_KG));
    }
}
