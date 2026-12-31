package com.example.lifecycle.practice;

import org.springframework.stereotype.Component;

/**
 * Оплата картой.
 *
 * <ul>
 *     <li>этот класс отвечает за {@link PaymentType#CARD};</li>
 *     <li>чтобы добавить другой тип оплаты, этот класс не меняйте: новая константа в {@link PaymentType}
 *     и новый класс-{@link PaymentStrategy}.</li>
 * </ul>
 */
@Component
public class CardPaymentStrategy implements PaymentStrategy {

    @Override
    public PaymentType getPaymentType() {
        return PaymentType.CARD;
    }
}
