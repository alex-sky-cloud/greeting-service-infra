package com.example.lifecycle.practice;

import org.springframework.stereotype.Component;

/**
 * Оплата картой.
 *
 * <p>Этот класс отвечает за {@link PaymentType#CARD}.
 * Чтобы добавить другой тип оплаты, этот класс не меняйте: новая константа в {@link PaymentType}
 * и новый класс-{@link PaymentStrategy}.</p>
 */
@Component
public class CardPaymentStrategy implements PaymentStrategy {

    @Override
    public PaymentType getPaymentType() {
        return PaymentType.CARD;
    }
}
