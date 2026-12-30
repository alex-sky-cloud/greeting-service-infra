package com.example.lifecycle.practice;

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
