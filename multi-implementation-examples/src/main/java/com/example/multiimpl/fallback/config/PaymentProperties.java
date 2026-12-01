package com.example.multiimpl.fallback.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Настройки {@code examples.payment} из {@code application.yml}.
 *
 * @param unavailableGateways шлюзы, которые учебный пример считает недоступными,
 *                            например {@code [stripe]}
 */
@ConfigurationProperties(prefix = "examples.payment")
public record PaymentProperties(
        @DefaultValue
        List<String> unavailableGateways) {

    /**
     * @param gatewayName имя шлюза, например {@code "stripe"}
     * @return {@code true}, если шлюз указан в {@code examples.payment.unavailable-gateways}
     */
    public boolean isUnavailable(String gatewayName) {
        return unavailableGateways.contains(gatewayName);
    }
}
