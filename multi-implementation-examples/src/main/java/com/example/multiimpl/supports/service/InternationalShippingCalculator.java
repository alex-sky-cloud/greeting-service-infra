package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.config.ShippingProperties;
import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingZone;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Доставка за границу.
 */
@Component
public class InternationalShippingCalculator implements ShippingCalculator {

    private final ShippingProperties shippingProperties;

    /**
     * @param shippingProperties тарифы и страна магазина
     */
    public InternationalShippingCalculator(ShippingProperties shippingProperties) {
        this.shippingProperties = shippingProperties;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return "international";
    }

    /**
     * Берётся за обычную посылку, если страна назначения не совпадает со страной магазина.
     * Тяжёлую посылку оставляет {@link FreightShippingCalculator}.
     */
    @Override
    public boolean supports(Parcel parcel) {
        boolean regularWeight = shippingProperties.isRegular(parcel.weightKg());
        ShippingZone zone = shippingProperties.zoneOf(parcel.destinationCountry());

        return regularWeight && zone == ShippingZone.INTERNATIONAL;
    }

    /**
     * Цена = вес × международный тариф.
     */
    @Override
    public BigDecimal calculate(Parcel parcel) {
        return parcel.weightKg().multiply(shippingProperties.internationalPricePerKg());
    }
}
