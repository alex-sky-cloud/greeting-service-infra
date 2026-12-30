package com.example.lifecycle.demo;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Подключает настройки демонстрации из {@code application.yml}.
 */
@Configuration
@EnableConfigurationProperties({
        DemoProperties.class,
        StartupProperties.class
})
public class DemoConfiguration {
}
