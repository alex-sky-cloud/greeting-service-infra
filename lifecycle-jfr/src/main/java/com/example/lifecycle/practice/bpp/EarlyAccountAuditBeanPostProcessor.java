package com.example.lifecycle.practice.bpp;

import com.example.lifecycle.jfr.bean.BeanSteps;
import com.example.lifecycle.service.AccountService;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ошибочный {@code BeanPostProcessor} шага 3.
 *
 * <ul>
 *     <li>интерфейс {@code Ordered} ставит обработчик в одну группу с создателем транзакционных proxy;</li>
 *     <li>конструктор требует {@link AccountService}, поэтому контейнер создаёт сервис раньше, чем рабочий список
 *     обработчиков собран;</li>
 *     <li>сервис остаётся без proxy, и вызов после старта идёт без транзакции.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "lifecycle.practice.bpp", havingValue = "early")
public class EarlyAccountAuditBeanPostProcessor
        implements BeanPostProcessor, Ordered, SmartInitializingSingleton {

    private static final int AUDIT_ORDER = 0;

    private static final long AUDIT_ACCOUNT_ID = 1;

    private final AccountService accountService;

    private final List<String> startedBeanNames = new CopyOnWriteArrayList<>();

    /**
     * Получает {@link AccountService} слишком рано: на шаге 3, пока создатель proxy ещё не в рабочем списке.
     *
     * @param accountService сервис счетов
     */
    public EarlyAccountAuditBeanPostProcessor(AccountService accountService) {
        this.accountService = accountService;
        BeanSteps.commit("earlyAccountAuditBeanPostProcessor", getClass(), "constructor",
                "AccountService type=" + accountService.getClass().getSimpleName());
    }

    /**
     * Порядок 0: обработчик попадает в группу {@code Ordered} вместе с создателем proxy.
     *
     * @return число порядка
     */
    @Override
    public int getOrder() {
        return AUDIT_ORDER;
    }

    /**
     * Запоминает имя созданного bean. Сервис здесь не вызывается.
     *
     * @param bean     созданный объект
     * @param beanName имя bean
     * @return тот же объект
     */
    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        startedBeanNames.add(beanName);
        return bean;
    }

    /**
     * Все singleton созданы, но {@link AccountService} уже лежит без proxy: транзакция не открывается.
     */
    @Override
    public void afterSingletonsInstantiated() {
        accountService.findById(AUDIT_ACCOUNT_ID);
        BeanSteps.commit("earlyAccountAuditBeanPostProcessor", getClass(), "audit",
                "beans=" + startedBeanNames.size()
                        + " service=" + accountService.getClass().getSimpleName());
    }
}
