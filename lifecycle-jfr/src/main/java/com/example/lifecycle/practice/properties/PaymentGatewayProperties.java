package com.example.lifecycle.practice.properties;

import com.example.lifecycle.jfr.bean.BeanSteps;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Адрес и таймаут платёжного шлюза из конспекта шага 7.
 *
 * <ul>
 *     <li>{@code ConfigurationPropertiesBindingPostProcessor.postProcessBeforeInitialization()}
 *     заполняет поля на шаге 7 и проверяет {@code @NotBlank};</li>
 *     <li>если поле {@code url} пустое, приложение не стартует.</li>
 * </ul>
 */
@ConfigurationProperties("payment.gateway")
@Validated
public class PaymentGatewayProperties {

    public static final String BEAN_LOG_NAME = "paymentGatewayProperties";

    @NotBlank
    private String url;

    /**
     * Сколько ждать ответ платёжного шлюза.
     *
     * <ul>
     *     <li>тип {@code Duration}: это длина ожидания, например {@code 5s}, а не момент на часах;</li>
     *     <li>{@code OffsetDateTime} здесь не подходит: yaml задаёт таймаут {@code payment.gateway.timeout}.</li>
     * </ul>
     */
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
