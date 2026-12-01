package com.example.multiimpl.fallback.service;

import com.example.multiimpl.fallback.domain.GatewayUnavailableException;
import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Проводит платёж через первый доступный шлюз. Список шлюзов сервис получает готовым
 * из {@code PaymentGatewayConfiguration}.
 */
@Service
public class PaymentService {

    private final List<PaymentGateway> gatewaysByPriority;

    /**
     * @param gatewaysByPriority bean-список из {@code PaymentGatewayConfiguration}
     */
    public PaymentService(List<PaymentGateway> gatewaysByPriority) {
        this.gatewaysByPriority = gatewaysByPriority;
    }

    /**
     * @param request заказ и сумма
     * @return результат оплаты
     * @throws GatewayUnavailableException если недоступны все шлюзы
     */
    public PaymentResult pay(PaymentRequest request) {
        // Использование множественной реализации: пробуем шлюзы по порядку, пока один не проведёт платёж
        for (PaymentGateway gateway : gatewaysByPriority) {
            try {
                return gateway.charge(request);
            } catch (GatewayUnavailableException exception) {
                // Шлюз недоступен: переходим к следующему шлюзу списка
            }
        }

        throw new GatewayUnavailableException("all gateways");
    }
}
