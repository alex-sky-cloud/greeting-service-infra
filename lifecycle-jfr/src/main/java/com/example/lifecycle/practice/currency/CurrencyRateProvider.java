package com.example.lifecycle.practice.currency;

import com.example.lifecycle.practice.currency.config.CurrencyRateConfig;

import com.example.lifecycle.jfr.bean.BeanSteps;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.InitializingBean;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Курсы валют из конспекта шага 8.
 *
 * <ul>
 *     <li>порядок: {@code CurrencyRateProvider.validateSettings()} с {@code @PostConstruct} на шаге 7,
 *     затем {@code CurrencyRateProvider.afterPropertiesSet()} по интерфейсу {@code InitializingBean},
 *     затем {@code CurrencyRateProvider.startRefresh()} — имя задано в {@code CurrencyRateConfig.currencyRateProvider()}
 *     как {@code initMethod};</li>
 *     <li>{@code CurrencyRateProvider.stopRefresh()} — шаг 11, имя задано там же как {@code destroyMethod}.</li>
 * </ul>
 */
public class CurrencyRateProvider implements InitializingBean {

    private final StubRatesClient ratesClient;

    /**
     * Как часто обновлять курсы в фоне.
     *
     * <ul>
     *     <li>тип {@code Duration}: это длина интервала, например {@code 5m}, а не момент на часах;</li>
     *     <li>{@code OffsetDateTime} здесь не подходит: конструктор получает промежуток между обновлениями.</li>
     * </ul>
     */
    private final Duration refreshInterval;

    private final Map<String, BigDecimal> rates = new ConcurrentHashMap<>();

    private ScheduledExecutorService scheduler;

    /**
     * @param ratesClient      клиент курсов
     * @param refreshInterval  интервал фонового обновления
     */
    public CurrencyRateProvider(StubRatesClient ratesClient, Duration refreshInterval) {
        this.ratesClient = ratesClient;
        this.refreshInterval = refreshInterval;
        BeanSteps.commit("currencyRateProvider", getClass(), "constructor",
                "interval=" + refreshInterval);
    }

    /**
     * Шаг 7: интервал должен быть больше нуля.
     */
    @PostConstruct
    public void validateSettings() {

        if (refreshInterval.isZero() || refreshInterval.isNegative()) {
            throw new IllegalStateException("Интервал обновления должен быть больше нуля");
        }
        BeanSteps.commit(
                "currencyRateProvider",
                getClass(),
                "postConstruct",
                "validateSettings"
        );
    }

    /**
     * Шаг 8 первым: загружает курсы до первого платежа.
     */
    @Override
    public void afterPropertiesSet() {
        rates.putAll(ratesClient.fetchRates());
        BeanSteps.commit("currencyRateProvider", getClass(), "afterPropertiesSet",
                "rates=" + rates.keySet());
    }

    /**
     * Шаг 8 вторым: имя задано в {@code initMethod}, аннотации на методе нет.
     */
    public void startRefresh() {
        scheduler = Executors.newSingleThreadScheduledExecutor();
        long periodMillis = refreshInterval.toMillis();
        scheduler.scheduleAtFixedRate(
                () -> rates.putAll(ratesClient.fetchRates()),
                periodMillis,
                periodMillis,
                TimeUnit.MILLISECONDS);
        BeanSteps.commit("currencyRateProvider", getClass(), "startRefresh",
                "periodMillis=" + periodMillis);
    }

    /**
     * Шаг 11: имя задано в {@code destroyMethod}.
     */
    public void stopRefresh() {
        if (scheduler != null) {
            scheduler.shutdown();
        }
        BeanSteps.commit("currencyRateProvider", getClass(), "stopRefresh", "");
    }

    /**
     * @param code код валюты
     * @return курс или {@code null}
     */
    public BigDecimal getRate(String code) {
        return rates.get(code);
    }
}
