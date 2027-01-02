package com.example.lifecycle.practice.audit;

import com.example.lifecycle.jfr.bean.BeanSteps;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;

/**
 * Буфер аудита из конспекта шага 11.
 *
 * <ul>
 *     <li>сначала {@code AuditBuffer.flushBeforeShutdown()} с {@code @PreDestroy}:
 *     остаток ещё можно сбросить, пока {@code auditExecutor} жив;</li>
 *     <li>затем {@code AuditBuffer.destroy()} по интерфейсу {@code DisposableBean};</li>
 *     <li>сам executor останавливается позже, как зависимость.</li>
 * </ul>
 */
@Component
public class AuditBuffer implements DisposableBean {

    private final ExecutorService auditExecutor;

    /**
     * @param auditExecutor поток сброса событий
     */
    public AuditBuffer(@Qualifier("auditExecutor") ExecutorService auditExecutor) {
        this.auditExecutor = auditExecutor;
        BeanSteps.commit(
                "auditBuffer",
                getClass(),
                "constructor",
                "executor=" + auditExecutor.getClass().getSimpleName()
        );
    }

    /**
     * Шаг 11 первым: executor ещё работает.
     */
    @PreDestroy
    public void flushBeforeShutdown() {
        auditExecutor.submit(() -> BeanSteps.commit(
                "auditBuffer",
                getClass(),
                "flush",
                "")
        );
        BeanSteps.commit(
                "auditBuffer",
                getClass(),
                "preDestroy",
                "flushBeforeShutdown"
        );
    }

    /**
     * Шаг 11 вторым: внутренние структуры буфера.
     */
    @Override
    public void destroy() {
        BeanSteps.commit(
                "auditBuffer",
                getClass(),
                "destroy",
                "");
    }
}