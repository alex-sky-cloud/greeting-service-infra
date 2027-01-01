package com.example.lifecycle.practice.tariff;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Ставит событие шага 10: контекст готов, все singleton созданы, {@code ApplicationReadyEvent} уже отправлен.
 */
@Component
public class ContextReadyTrace {

    /**
     * Фиксирует событие готовности контекста.
     *
     * @param event событие Spring Boot после старта
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady(ApplicationReadyEvent event) {
        BeanSteps.commit("applicationContext", getClass(), "contextReady",
                event.getClass().getSimpleName());
    }
}
