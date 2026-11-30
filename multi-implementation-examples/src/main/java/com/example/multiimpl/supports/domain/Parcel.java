package com.example.multiimpl.supports.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Посылка, для которой нужно посчитать доставку.
 *
 * @param weightKg           вес в килограммах, например {@code 2.5}
 * @param destinationCountry код страны назначения ISO 3166, например {@code "RU"} или {@code "DE"}
 */
public record Parcel(
        @Positive
        BigDecimal weightKg,

        @NotBlank
        String destinationCountry) {
}
