package com.example.lifecycle.practice;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Регистрирует {@link CurrencyRateProvider} с {@code initMethod} и {@code destroyMethod}.
 *
 * <p>Имена методов контейнер записывает в {@code BeanDefinition}. Сам {@code startRefresh}
 * здесь не вызывается.</p>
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
