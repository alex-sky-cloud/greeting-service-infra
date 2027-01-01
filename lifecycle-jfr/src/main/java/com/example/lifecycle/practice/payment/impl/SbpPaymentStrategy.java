package com.example.lifecycle.practice.payment.impl;

import com.example.lifecycle.practice.payment.PaymentStrategy;
import com.example.lifecycle.practice.payment.PaymentType;

import org.springframework.stereotype.Component;

/**
 * Оплата через СБП.
 *
 * <ul>
 *     <li>этот класс отвечает за {@link PaymentType#SBP};</li>
 *     <li>чтобы добавить другой тип оплаты, этот класс не меняйте: новая константа в {@link PaymentType}
 *     и новый класс-{@link PaymentStrategy}.</li>
 * </ul>
 */
@Component
public class SbpPaymentStrategy implements PaymentStrategy {

    @Override
    public PaymentType getPaymentType() {
        return PaymentType.SBP;
    }
}
