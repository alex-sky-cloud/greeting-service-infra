package com.example.lifecycle.practice.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Ошибочный путь шага 5: поле с {@code @Value} читают в конструкторе.
 *
 * <ul>
 *     <li>конструктор выполняется на шаге 4;</li>
 *     <li>поле {@code maxAttempts} заполняется только на шаге 5, поэтому здесь оно ещё равно 0, и приложение не стартует.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "lifecycle.practice.value", havingValue = "field")
public class PaymentRetryFieldProbe {

    @Value("${payment.retry.max-attempts:3}")
    private int maxAttempts;

    /**
     * Проверяет число попыток слишком рано: {@code @Value} ещё не сработал.
     */
    public PaymentRetryFieldProbe() {
        if (maxAttempts <= 0) {
            throw new IllegalStateException("Число попыток должно быть положительным");
        }
    }
}
