package com.example.lifecycle.practice;

import org.springframework.stereotype.Component;

/**
 * Оплата через СБП.
 *
 * <p>Этот класс отвечает за {@link PaymentType#SBP}.
 * Чтобы добавить другой тип оплаты, этот класс не меняйте: новая константа в {@link PaymentType}
 * и новый класс-{@link PaymentStrategy}.</p>
 */
@Component
public class SbpPaymentStrategy implements PaymentStrategy {

    @Override
    public PaymentType getPaymentType() {
        return PaymentType.SBP;
    }
}
