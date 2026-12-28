package com.example.lifecycle.practice;

import org.springframework.stereotype.Component;

/**
 * Оплата через СБП.
 */
@Component
public class SbpPaymentStrategy implements PaymentStrategy {

    @Override
    public PaymentType getPaymentType() {
        return PaymentType.SBP;
    }
}
