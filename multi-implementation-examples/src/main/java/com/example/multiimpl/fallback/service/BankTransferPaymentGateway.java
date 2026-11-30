package com.example.multiimpl.fallback.service;

import com.example.multiimpl.fallback.config.PaymentProperties;
import com.example.multiimpl.fallback.domain.GatewayUnavailableException;
import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Шлюз банковского перевода. Место в очереди попыток задаёт {@code examples.payment.gateway-priority}.
 */
@Component
public class BankTransferPaymentGateway implements PaymentGateway {

    private static final String GATEWAY_NAME = "bank-transfer";

    private final PaymentProperties paymentProperties;

    /**
     * @param paymentProperties настройки, по которым шлюз узнаёт, что он "недоступен"
     */
    public BankTransferPaymentGateway(PaymentProperties paymentProperties) {
        this.paymentProperties = paymentProperties;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return GATEWAY_NAME;
    }

    /**
     * Проводит платёж или бросает {@link GatewayUnavailableException}, если шлюз отмечен
     * недоступным в настройках.
     */
    @Override
    public PaymentResult charge(PaymentRequest request) {
        // Имитация сбоя внешнего сервиса для учебного примера
        if (paymentProperties.isUnavailable(GATEWAY_NAME)) {
            throw new GatewayUnavailableException(GATEWAY_NAME);
        }

        String transactionId = "bt_" + UUID.randomUUID();
        return new PaymentResult(request.orderId(), request.amount(), GATEWAY_NAME, transactionId, List.of());
    }
}
