package com.example.lifecycle.practice;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Число повторных попыток платежа из {@code application.yml}.
 *
 * <p>Класс заполняется на шаге 5 обработчиком {@code ConfigurationPropertiesBindingPostProcessor}.
 * Значение по умолчанию 3, чтобы приложение стартовало без параметра в файле.</p>
 */
@ConfigurationProperties("payment.retry")
public class PaymentRetryProperties {

    private static final int DEFAULT_MAX_ATTEMPTS = 3;

    private int maxAttempts = DEFAULT_MAX_ATTEMPTS;

    /**
     * Число повторных попыток.
     *
     * @return значение из {@code payment.retry.max-attempts}
     */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * Записывает число попыток из {@code application.yml}.
     *
     * @param maxAttempts число попыток
     */
    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }
}
