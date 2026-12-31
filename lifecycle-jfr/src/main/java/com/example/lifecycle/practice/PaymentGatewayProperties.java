package com.example.lifecycle.practice;

import com.example.lifecycle.jfr.BeanSteps;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Адрес и таймаут платёжного шлюза из конспекта шага 7.
 *
 * <ul>
 *     <li>{@code ConfigurationPropertiesBindingPostProcessor} заполняет поля на шаге 7 и проверяет {@code @NotBlank};</li>
 *     <li>если поле {@code url} пустое, приложение не стартует.</li>
 * </ul>
 */
@ConfigurationProperties("payment.gateway")
@Validated
public class PaymentGatewayProperties {

    public static final String BEAN_LOG_NAME = "paymentGatewayProperties";

    @NotBlank
    private String url;

    private Duration timeout = Duration.ofSeconds(5);

    /**
     * Шаг 4: поля ещё не прочитаны из {@code application.yml}.
     */
    public PaymentGatewayProperties() {
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "constructor",
                "url=" + url);
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "setUrl",
                "url=" + url);
    }

    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }
}
