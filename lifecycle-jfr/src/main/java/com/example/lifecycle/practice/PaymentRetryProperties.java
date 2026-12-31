package com.example.lifecycle.practice;

import com.example.lifecycle.jfr.BeanSteps;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Число повторных попыток платежа из {@code application.yml}.
 *
 * <ul>
 *     <li>значения из {@code Environment} записывает {@code ConfigurationPropertiesBindingPostProcessor}
 *     на шаге 7, в методе {@code postProcessBeforeInitialization()};</li>
 *     <li>значение по умолчанию 3, чтобы приложение стартовало без параметра в файле.</li>
 * </ul>
 */
@ConfigurationProperties("payment.retry")
public class PaymentRetryProperties {

    public static final String BEAN_LOG_NAME = "paymentRetryProperties";

    private static final int DEFAULT_MAX_ATTEMPTS = 3;

    private int maxAttempts = DEFAULT_MAX_ATTEMPTS;

    /**
     * Шаг 4 этого объекта: поле ещё равно значению по умолчанию, файл ещё не записан в поля.
     */
    public PaymentRetryProperties() {
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "constructor",
                "maxAttempts=" + maxAttempts);
    }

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
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "setMaxAttempts",
                "maxAttempts=" + maxAttempts);
    }
}
