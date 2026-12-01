package com.example.multiimpl.fallback.config;

import com.example.multiimpl.fallback.service.BankTransferPaymentGateway;
import com.example.multiimpl.fallback.service.PayPalPaymentGateway;
import com.example.multiimpl.fallback.service.PaymentGateway;
import com.example.multiimpl.fallback.service.StripePaymentGateway;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Собирает платёжные шлюзы в список в порядке попыток.
 */
@Configuration
public class PaymentGatewayConfiguration {

    /**
     * Регистрирует bean {@code List<PaymentGateway>}.
     *
     * @param paymentProperties настройки, по которым шлюз узнаёт, что он недоступен
     * @return шлюзы в порядке попыток: основной, первый резервный, второй резервный
     */
    @Bean
    public List<PaymentGateway> paymentGatewaysByPriority(PaymentProperties paymentProperties) {
        // Сборка множественной реализации: порядок попыток задаёт порядок элементов в этом списке
        return List.of(
                new StripePaymentGateway(paymentProperties.isUnavailable(StripePaymentGateway.NAME)),
                new PayPalPaymentGateway(paymentProperties.isUnavailable(PayPalPaymentGateway.NAME)),
                new BankTransferPaymentGateway(paymentProperties.isUnavailable(BankTransferPaymentGateway.NAME)));
    }
}
