package com.example.lifecycle.practice.config;

import com.example.lifecycle.practice.properties.PaymentGatewayProperties;
import com.example.lifecycle.practice.properties.PaymentRetryProperties;
import com.example.lifecycle.practice.properties.PracticeProperties;
import com.example.lifecycle.practice.proxy.NotificationService;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Подключает настройки практики и {@code @Async} для {@link NotificationService}.
 */
@Configuration
@EnableAsync
@EnableConfigurationProperties({
        PaymentRetryProperties.class,
        PaymentGatewayProperties.class,
        PracticeProperties.class
})
public class PracticeConfiguration {
}
