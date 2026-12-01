package com.example.multiimpl.fallback.service;

import com.example.multiimpl.fallback.domain.GatewayUnavailableException;
import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;

/**
 * Контракт платёжного шлюза. Реализации: {@link StripePaymentGateway}, {@link PayPalPaymentGateway},
 * {@link BankTransferPaymentGateway}.
 */
public interface PaymentGateway {

    /**
     * @param request заказ и сумма
     * @return результат оплаты
     * @throws GatewayUnavailableException если шлюз сейчас не принимает платежи
     */
    PaymentResult charge(PaymentRequest request);
}
