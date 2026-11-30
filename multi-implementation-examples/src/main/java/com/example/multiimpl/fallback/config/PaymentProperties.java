package com.example.multiimpl.fallback.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Настройки примера {@code fallback} из {@code application.yml}, префикс {@code examples.payment}.
 *
 * @param gatewayPriority     имена шлюзов в том порядке, в котором сервис их пробует,
 *                            например {@code [stripe, paypal, bank-transfer]}.
 *                            Порядок — бизнес-решение, поэтому он живёт в настройках,
 *                            а не в классах реализаций.
 * @param unavailableGateways имена шлюзов, которые нужно считать недоступными,
 *                            например {@code [stripe]}. Так в учебном примере
 *                            имитируется сбой внешнего сервиса.
 */
@ConfigurationProperties(prefix = "examples.payment")
public record PaymentProperties(
        @DefaultValue List<String> gatewayPriority,
        @DefaultValue List<String> unavailableGateways) {

    /**
     * Делает списки неизменяемыми. {@code @DefaultValue} без значения заставляет Spring Boot
     * привязать пустой список, если настройка не задана, поэтому {@code null} сюда не приходит.
     */
    public PaymentProperties {
        gatewayPriority = List.copyOf(gatewayPriority);
        unavailableGateways = List.copyOf(unavailableGateways);
    }

    /**
     * Проверяет, отмечен ли шлюз как недоступный.
     *
     * @param gatewayName имя шлюза, например {@code "stripe"}
     * @return {@code true}, если шлюз указан в {@code examples.payment.unavailable-gateways}
     */
    public boolean isUnavailable(String gatewayName) {
        return unavailableGateways.contains(gatewayName);
    }
}
