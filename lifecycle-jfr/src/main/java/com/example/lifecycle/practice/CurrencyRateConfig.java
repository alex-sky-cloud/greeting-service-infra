package com.example.lifecycle.practice;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Регистрирует {@link CurrencyRateProvider} с {@code initMethod} и {@code destroyMethod}.
 *
 * <ul>
 *     <li>имена методов контейнер записывает в {@code BeanDefinition};</li>
 *     <li>сам метод {@code startRefresh()} здесь не вызывается.</li>
 * </ul>
 */
@Configuration
public class CurrencyRateConfig {

    private static final Duration REFRESH_INTERVAL = Duration.ofMinutes(5);

    /**
     * @param ratesClient учебный клиент курсов
     * @return провайдер курсов
     */
    @Bean(initMethod = "startRefresh", destroyMethod = "stopRefresh")
    public CurrencyRateProvider currencyRateProvider(StubRatesClient ratesClient) {
        return new CurrencyRateProvider(ratesClient, REFRESH_INTERVAL);
    }
}
