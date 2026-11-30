package com.example.multiimpl.supports.service;

import com.example.multiimpl.supports.config.ShippingProperties;
import com.example.multiimpl.supports.domain.Parcel;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Грузовая доставка для тяжёлых посылок в любую страну.
 *
 * <p>Калькуляторы по стране не берут тяжёлые посылки, поэтому правила не пересекаются
 * и порядок калькуляторов в списке ни на что не влияет.
 */
@Component
public class FreightShippingCalculator implements ShippingCalculator {

    private final ShippingProperties shippingProperties;

    /**
     * @param shippingProperties тарифы и порог веса
     */
    public FreightShippingCalculator(ShippingProperties shippingProperties) {
        this.shippingProperties = shippingProperties;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return "freight";
    }

    /**
     * Берётся за посылку, если её вес больше порога {@code examples.shipping.freight-threshold-kg}.
     */
    @Override
    public boolean supports(Parcel parcel) {
        return shippingProperties.isFreight(parcel.weightKg());
    }

    /**
     * Цена = вес × тариф грузовой доставки.
     */
    @Override
    public BigDecimal calculate(Parcel parcel) {
        return parcel.weightKg().multiply(shippingProperties.freightPricePerKg());
    }
}
