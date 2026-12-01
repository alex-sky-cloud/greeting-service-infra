package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;
import java.math.BigDecimal;

/**
 * Доставка по России.
 */
public class DomesticShippingCalculator implements ShippingCalculator {

    private static final String HOME_COUNTRY = "RU";

    private static final BigDecimal PRICE_PER_KG = new BigDecimal("50");

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean supports(Parcel parcel) {
        return HOME_COUNTRY.equalsIgnoreCase(parcel.destinationCountry());
    }

    /**
     * Цена = вес × 50.
     */
    @Override
    public ShippingQuote calculate(Parcel parcel) {
        return new ShippingQuote("domestic", parcel.weightKg().multiply(PRICE_PER_KG));
    }
}
