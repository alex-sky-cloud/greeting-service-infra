package com.example.lifecycle.practice.bpp;

import com.example.lifecycle.jfr.bean.BeanSteps;
import com.example.lifecycle.service.AccountService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Правильный {@code BeanPostProcessor} шага 3.
 *
 * <ul>
 *     <li>интерфейс {@code Ordered} тот же, но в конструктор передаётся {@link ObjectProvider};</li>
 *     <li>сам {@link AccountService} на шаге 3 не создаётся и позже получает транзакционный proxy;</li>
 *     <li>во время создания bean обработчик только запоминает имена;</li>
 *     <li>транзакционный сервис вызывается один раз, когда созданы все singleton:
 *     так сервис не запрашивается, пока он сам ещё создаётся.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "lifecycle.practice.bpp", havingValue = "provider")
public class ProviderAccountAuditBeanPostProcessor
        implements BeanPostProcessor, Ordered, SmartInitializingSingleton {

    private static final int AUDIT_ORDER = 0;

    private static final long AUDIT_ACCOUNT_ID = 1;

    private final ObjectProvider<AccountService> accountServiceProvider;

    private final List<String> startedBeanNames = new CopyOnWriteArrayList<>();

    /**
     * Принимает поставщик, а не сам сервис. На шаге 3 контейнер создаёт только объект-поставщик.
     *
     * @param accountServiceProvider поставщик {@link AccountService}
     */
    public ProviderAccountAuditBeanPostProcessor(ObjectProvider<AccountService> accountServiceProvider) {
        this.accountServiceProvider = accountServiceProvider;
        BeanSteps.commit(
                "providerAccountAuditBeanPostProcessor",
                getClass(), "constructor",
                "ObjectProvider, AccountService ещё нет, provider="
                        + accountServiceProvider.getClass().getName()
        );
    }

    /**
     * Порядок 0: тот же, что у ошибочного варианта. Разница только в {@link ObjectProvider}.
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
     * Все singleton созданы: сервис уже обёрнут в proxy, вызов идёт в транзакции.
     */
    @Override
    public void afterSingletonsInstantiated() {
        AccountService accountService = accountServiceProvider.getObject();
        accountService.findById(AUDIT_ACCOUNT_ID);
        BeanSteps.commit("providerAccountAuditBeanPostProcessor", getClass(), "audit",
                "beans=" + startedBeanNames.size()
                        + " service=" + accountService.getClass().getSimpleName());
    }
}
