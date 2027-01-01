package com.example.lifecycle.practice.tariff;

import com.example.lifecycle.practice.order.OrderOutboxWorker;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Прогрев кэша тарифов из конспекта шага 10.
 *
 * <ul>
 *     <li>на шаге 7 proxy ещё нет, поэтому этот вызов нельзя ставить в метод с {@code @PostConstruct}.</li>
 * </ul>
 */
@Component
public class CacheWarmupListener {

    private final TariffService tariffService;

    private final OrderOutboxWorker orderOutboxWorker;

    /**
     * @param tariffService     сервис тарифов, уже с proxy
     * @param orderOutboxWorker обработчик outbox, имя bean уже получено на шаге 6
     */
    public CacheWarmupListener(TariffService tariffService, OrderOutboxWorker orderOutboxWorker) {
        this.tariffService = tariffService;
        this.orderOutboxWorker = orderOutboxWorker;
    }

    /**
     * Шаг 10: все bean и их proxy уже готовы.
     *
     * @param event событие готовности Spring Boot
     */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUpCache(ApplicationReadyEvent event) {
        tariffService.loadActiveTariffsToCache();
        orderOutboxWorker.processBatch(1);
        BeanSteps.commit("cacheWarmupListener", getClass(), "applicationReady",
                event.getClass().getSimpleName());
    }
}
