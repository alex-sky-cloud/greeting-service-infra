package com.example.lifecycle.practice;

import org.springframework.stereotype.Component;

/**
 * Оплата картой.
 */
@Component
public class CardPaymentStrategy implements PaymentStrategy {

    @Override
    public PaymentType getPaymentType() {
        return PaymentType.CARD;
    }
}
