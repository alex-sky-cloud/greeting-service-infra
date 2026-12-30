package com.example.lifecycle.practice;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thread pool сброса аудита из конспекта шага 11.
 *
 * <p>У {@code ExecutorService} есть публичный {@code shutdown()}, его указывают в {@code destroyMethod}.</p>
 */
@Configuration
public class AuditConfig {

    /**
     * @return один рабочий поток для сброса событий аудита
     */
    @Bean(destroyMethod = "shutdown")
    public ExecutorService auditExecutor() {
        return Executors.newSingleThreadExecutor();
    }
}
