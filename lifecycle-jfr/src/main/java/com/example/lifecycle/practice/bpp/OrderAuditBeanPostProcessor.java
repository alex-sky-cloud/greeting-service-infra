package com.example.lifecycle.practice.bpp;

import com.example.lifecycle.practice.order.OrderService;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Правильный {@code BeanPostProcessor} из конспекта шага 3.
 *
 * <ul>
 *     <li>в конструктор передают {@link ObjectProvider}{@code <OrderService>}, а не сам сервис;</li>
 *     <li>аудит вызывается в {@code OrderAuditBeanPostProcessor.afterSingletonsInstantiated()}
 *     по интерфейсу {@code SmartInitializingSingleton}, когда proxy уже на месте.</li>
 * </ul>
 */
@Component
public class OrderAuditBeanPostProcessor
        implements BeanPostProcessor, Ordered, SmartInitializingSingleton {

    private static final int AUDIT_ORDER = 0;

    private final ObjectProvider<OrderService> orderServiceProvider;

    private final List<String> startedBeanNames = new CopyOnWriteArrayList<>();

    /**
     * На шаге 3 контейнер создаёт только объект-поставщик, не {@link OrderService}.
     *
     * @param orderServiceProvider поставщик {@link OrderService}
     */
    public OrderAuditBeanPostProcessor(ObjectProvider<OrderService> orderServiceProvider) {
        this.orderServiceProvider = orderServiceProvider;
        BeanSteps.commit(
                "orderAuditBeanPostProcessor",
                getClass(),
                "constructor",
                "ObjectProvider, OrderService ещё нет, provider="
                        + orderServiceProvider.getClass().getName()
        );
    }

    @Override
    public int getOrder() {
        return AUDIT_ORDER;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        startedBeanNames.add(beanName);
        return bean;
    }

    @Override
    public void afterSingletonsInstantiated() {
        OrderService orderService = orderServiceProvider.getObject();
        orderService.recordComponentStart("orderAuditBeanPostProcessor");
        BeanSteps.commit(
                "orderAuditBeanPostProcessor",
                getClass(), "afterSingletonsInstantiated",
                "started=" + startedBeanNames.size()
                        + " service=" + orderService.getClass().getSimpleName()
        );
    }
}
