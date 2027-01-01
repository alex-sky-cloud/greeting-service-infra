package com.example.lifecycle.practice.payment;

import com.example.lifecycle.practice.properties.PaymentRetryProperties;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Правильный путь шага 5: число попыток приходит аргументом конструктора.
 *
 * <ul>
 *     <li>{@link PaymentRetryProperties} к этому моменту уже заполнен из {@code application.yml}.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "lifecycle.practice.value", havingValue = "properties")
public class PaymentRetryConstructorProbe {

    private final int maxAttempts;

    /**
     * Читает число попыток из уже заполненных свойств.
     *
     * @param retryProperties настройки {@code payment.retry}
     */
    public PaymentRetryConstructorProbe(PaymentRetryProperties retryProperties) {
        this.maxAttempts = retryProperties.getMaxAttempts();
        if (maxAttempts <= 0) {
            throw new IllegalStateException("Число попыток должно быть положительным");
        }
        BeanSteps.commit("paymentRetryConstructorProbe", getClass(), "constructor",
                "maxAttempts=" + maxAttempts);
    }
}
