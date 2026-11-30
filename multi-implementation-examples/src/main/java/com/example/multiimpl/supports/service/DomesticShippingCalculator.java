package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.config.ShippingProperties;
import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingZone;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Доставка внутри страны магазина.
 */
@Component
public class DomesticShippingCalculator implements ShippingCalculator {

    private final ShippingProperties shippingProperties;

    /**
     * @param shippingProperties тарифы и страна магазина
     */
    public DomesticShippingCalculator(ShippingProperties shippingProperties) {
        this.shippingProperties = shippingProperties;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return "domestic";
    }

    /**
     * Берётся за обычную посылку, если страна назначения совпадает со страной магазина.
     * Тяжёлую посылку оставляет {@link FreightShippingCalculator}.
     */
    @Override
    public boolean supports(Parcel parcel) {
        boolean regularWeight = shippingProperties.isRegular(parcel.weightKg());
        ShippingZone zone = shippingProperties.zoneOf(parcel.destinationCountry());

        return regularWeight && zone == ShippingZone.DOMESTIC;
    }

    /**
     * Цена = вес × внутренний тариф.
     */
    @Override
    public BigDecimal calculate(Parcel parcel) {
        return parcel.weightKg().multiply(shippingProperties.domesticPricePerKg());
    }
}
