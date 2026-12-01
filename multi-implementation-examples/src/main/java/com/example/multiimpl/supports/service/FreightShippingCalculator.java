package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;
import java.math.BigDecimal;

/**
 * Грузовая доставка посылок тяжелее 30 кг в любую страну.
 */
public class FreightShippingCalculator implements ShippingCalculator {

    private static final BigDecimal HEAVY_PARCEL_KG = new BigDecimal("30");

    private static final BigDecimal PRICE_PER_KG = new BigDecimal("120");

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean supports(Parcel parcel) {
        return parcel.weightKg().compareTo(HEAVY_PARCEL_KG) > 0;
    }

    /**
     * Цена = вес × 120.
     */
    @Override
    public ShippingQuote calculate(Parcel parcel) {
        return new ShippingQuote("freight", parcel.weightKg().multiply(PRICE_PER_KG));
    }
}
