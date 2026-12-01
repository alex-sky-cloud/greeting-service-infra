package com.example.multiimpl.fallback.service;

import com.example.multiimpl.fallback.domain.GatewayUnavailableException;
import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;

/**
 * Шлюз банковского перевода. Объект создаёт {@code PaymentGatewayConfiguration}.
 */
public class BankTransferPaymentGateway implements PaymentGateway {

    public static final String NAME = "bank-transfer";

    private final boolean unavailable;

    /**
     * @param unavailable {@code true}, если учебный пример имитирует сбой шлюза
     */
    public BankTransferPaymentGateway(boolean unavailable) {
        this.unavailable = unavailable;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PaymentResult charge(PaymentRequest request) {
        if (unavailable) {
            throw new GatewayUnavailableException(NAME);
        }

        return new PaymentResult(request.orderId(), NAME);
    }
}
