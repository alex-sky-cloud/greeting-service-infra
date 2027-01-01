package com.example.lifecycle.practice.payment;

import com.example.lifecycle.practice.properties.PaymentRetryProperties;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.stereotype.Component;

/**
 * Клиент платёжного шлюза из конспекта шага 5.
 *
 * <ul>
 *     <li>число попыток приходит аргументом конструктора из уже заполненного {@link PaymentRetryProperties};</li>
 *     <li>поле с {@code @Value} здесь не читают.</li>
 * </ul>
 */
@Component
public class PaymentClient {

    private final int maxAttempts;

    /**
     * Значение уже готово: {@link PaymentRetryProperties} прошёл свой жизненный цикл раньше.
     *
     * @param retryProperties настройки {@code payment.retry}
     */
    public PaymentClient(PaymentRetryProperties retryProperties) {

        this.maxAttempts = retryProperties.getMaxAttempts();

        if (maxAttempts <= 0) {
            throw new IllegalStateException("Число попыток должно быть положительным");
        }

        BeanSteps.commit("paymentClient", getClass(), "constructor",
                "maxAttempts=" + maxAttempts);
    }

    /**
     * @return число повторных попыток
     */
    public int getMaxAttempts() {
        return maxAttempts;
    }
}
