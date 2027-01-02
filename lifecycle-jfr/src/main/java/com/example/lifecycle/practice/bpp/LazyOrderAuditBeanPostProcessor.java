package com.example.lifecycle.practice.bpp;

import com.example.lifecycle.practice.order.OrderService;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Вариант шага 3 из конспекта: поле {@link OrderService} с {@code @Lazy}.
 *
 * <ul>
 *     <li>на шаге 3 в поле лежит заглушка-proxy, не готовый сервис;</li>
 *     <li>первый вызов метода ищет bean уже после шага 9.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "lifecycle.practice.bpp", havingValue = "lazy")
public class LazyOrderAuditBeanPostProcessor
        implements BeanPostProcessor, Ordered, SmartInitializingSingleton {

    private static final int AUDIT_ORDER = 0;

    @Autowired
    @Lazy
    private OrderService orderService;

    private final List<String> startedBeanNames = new CopyOnWriteArrayList<>();

    /**
     * Пустой конструктор: {@link OrderService} на шаге 3 не запрашивается.
     */
    public LazyOrderAuditBeanPostProcessor() {
        BeanSteps.commit(
                "lazyOrderAuditBeanPostProcessor",
                getClass(),
                "constructor",
                "@Lazy, OrderService ещё нет"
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
        orderService.recordComponentStart("lazyOrderAuditBeanPostProcessor");
        BeanSteps.commit(
                "lazyOrderAuditBeanPostProcessor",
                getClass(),
                "afterSingletonsInstantiated",
                "started=" + startedBeanNames.size()
                        + " service=" + orderService.getClass().getSimpleName()
        );
    }
}
