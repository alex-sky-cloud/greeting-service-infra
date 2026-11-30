package com.example.multiimpl.supports.config;

import com.example.multiimpl.supports.domain.ShippingZone;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Тарифы доставки из {@code application.yml}, префикс {@code examples.shipping}.
 *
 * @param homeCountry              страна магазина, например {@code "RU"}
 * @param domesticPricePerKg       цена за килограмм внутри страны
 * @param internationalPricePerKg  цена за килограмм за границу
 * @param freightPricePerKg        цена за килограмм грузовой доставки
 * @param freightThresholdKg       вес, начиная с которого посылка едет грузовой доставкой
 */
@ConfigurationProperties(prefix = "examples.shipping")
public record ShippingProperties(
        String homeCountry,
        BigDecimal domesticPricePerKg,
        BigDecimal internationalPricePerKg,
        BigDecimal freightPricePerKg,
        BigDecimal freightThresholdKg) {

    /**
     * @param weightKg вес посылки
     * @return {@code true}, если посылка тяжелее порога и едет грузовой доставкой
     */
    public boolean isFreight(BigDecimal weightKg) {
        return weightKg.compareTo(freightThresholdKg) > 0;
    }

    /**
     * @param weightKg вес посылки
     * @return {@code true}, если посылка не тяжелее порога и едет обычной доставкой
     */
    public boolean isRegular(BigDecimal weightKg) {
        return weightKg.compareTo(freightThresholdKg) <= 0;
    }

    /**
     * Определяет зону доставки по стране назначения.
     *
     * @param destinationCountry страна назначения, например {@code "DE"}
     * @return {@link ShippingZone#DOMESTIC} для страны магазина, иначе {@link ShippingZone#INTERNATIONAL}
     */
    public ShippingZone zoneOf(String destinationCountry) {
        if (homeCountry.equalsIgnoreCase(destinationCountry)) {
            return ShippingZone.DOMESTIC;
        }

        return ShippingZone.INTERNATIONAL;
    }
}
