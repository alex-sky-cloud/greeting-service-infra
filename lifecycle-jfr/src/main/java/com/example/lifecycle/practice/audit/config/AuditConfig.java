package com.example.lifecycle.practice.audit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thread pool сброса аудита из конспекта шага 11.
 *
 * <ul>
 *     <li>у {@code ExecutorService} есть публичный {@code shutdown()}.
 *     Его указывают в {@code @Bean(destroyMethod = "shutdown")} на {@code AuditConfig.auditExecutor()}.</li>
 * </ul>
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
