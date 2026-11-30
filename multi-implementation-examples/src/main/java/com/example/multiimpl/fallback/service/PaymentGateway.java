package com.example.multiimpl.fallback.service;

import com.example.multiimpl.fallback.domain.GatewayUnavailableException;
import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;

/**
 * Контракт платёжного шлюза. У контракта несколько реализаций: {@link StripePaymentGateway},
 * {@link PayPalPaymentGateway}, {@link BankTransferPaymentGateway}.
 *
 * <p>Реализация ничего не знает о своём приоритете. Порядок попыток задаёт настройка
 * {@code examples.payment.gateway-priority}, а {@link PaymentService} сопоставляет её
 * с реализациями по {@link #name()}.
 */
public interface PaymentGateway {

    /**
     * @return короткое имя шлюза, например {@code "stripe"}
     */
    String name();

    /**
     * Списывает деньги по запросу.
     *
     * @param request заказ и сумма
     * @return результат оплаты
     * @throws GatewayUnavailableException если шлюз сейчас не принимает платежи
     */
    PaymentResult charge(PaymentRequest request);
}
