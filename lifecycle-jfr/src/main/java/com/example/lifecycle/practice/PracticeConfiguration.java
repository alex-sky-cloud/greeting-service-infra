package com.example.lifecycle.practice;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Подключает {@link PaymentRetryProperties} к контейнеру.
 */
@Configuration
@EnableConfigurationProperties(PaymentRetryProperties.class)
public class PracticeConfiguration {
}
