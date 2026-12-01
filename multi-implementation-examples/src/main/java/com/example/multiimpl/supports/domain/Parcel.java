package com.example.multiimpl.supports.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Посылка, для которой нужно посчитать доставку.
 *
 * @param weightKg           вес в килограммах
 * @param destinationCountry страна назначения, например {@code "DE"}
 */
public record Parcel(
        @Positive
        BigDecimal weightKg,

        @NotBlank
        String destinationCountry) {
}
