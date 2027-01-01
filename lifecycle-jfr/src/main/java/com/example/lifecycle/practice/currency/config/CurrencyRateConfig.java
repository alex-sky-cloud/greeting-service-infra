package com.example.lifecycle.practice.currency.config;

import com.example.lifecycle.practice.currency.CurrencyRateProvider;
import com.example.lifecycle.practice.currency.StubRatesClient;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Регистрирует {@link CurrencyRateProvider} с {@code initMethod} и {@code destroyMethod}.
 *
 * <ul>
 *     <li>имена {@code CurrencyRateProvider.startRefresh()} и {@code CurrencyRateProvider.stopRefresh()}
 *     контейнер записывает в {@code BeanDefinition} из {@code @Bean(initMethod, destroyMethod)}
 *     на методе {@code CurrencyRateConfig.currencyRateProvider()};</li>
 *     <li>сам {@code CurrencyRateProvider.startRefresh()} в этом классе не вызывается.</li>
 * </ul>
 */
@Configuration
public class CurrencyRateConfig {

    /**
     * Интервал фонового обновления курсов.
     * Тип {@code Duration}: это длина промежутка {@code 5m}, а не момент {@code OffsetDateTime}.
     */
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
