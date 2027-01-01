package com.example.lifecycle.service.impl;

import com.example.lifecycle.domain.dto.AccountResponse;
import com.example.lifecycle.jfr.BeanSteps;
import com.example.lifecycle.jfr.TransactionJfrSynchronization;
import com.example.lifecycle.jfr.TransactionSteps;
import com.example.lifecycle.practice.PracticeProperties;
import com.example.lifecycle.repository.AccountRepository;
import com.example.lifecycle.service.AccountService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.BeanNameAware;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.ApplicationStartupAware;
import org.springframework.core.metrics.ApplicationStartup;
import org.springframework.core.metrics.StartupStep;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Сервис счетов на {@code JdbcTemplate}. На нём виден полный жизненный цикл bean и транзакция.
 *
 * <ol>
 *     <li>конструктор — Spring передаёт {@link AccountRepository}, то есть proxy {@code JdbcAccountRepository};</li>
 *     <li>метод {@code populateBean()} — заполнение свойств, событие ставит пользовательский класс {@code LifecycleTraceProcessor};</li>
 *     <li>метод {@code BeanNameAware.setBeanName()};</li>
 *     <li>метод {@code ApplicationStartupAware.setApplicationStartup()} — его вызывает {@code ApplicationContextAwareProcessor} в фазе before;</li>
 *     <li>метод {@code postProcessBeforeInitialization()} собственного BPP;</li>
 *     <li>метод с {@code @PostConstruct} — проверка, что Flyway уже заполнил таблицу;</li>
 *     <li>метод {@code InitializingBean.afterPropertiesSet()};</li>
 *     <li>метод {@code postProcessAfterInitialization()} — транзакционный proxy {@code AccountServiceImpl$$SpringCGLIB$$0};</li>
 *     <li>метод {@code findById()} — {@code @Transactional} и JDBC;</li>
 *     <li>метод с {@code @PreDestroy} и метод {@code DisposableBean.destroy()} — остановка контекста.</li>
 * </ol>
 *
 * <ul>
 *     <li>интерфейсы {@code BeanNameAware}, {@code InitializingBean}, {@code DisposableBean} в рабочем коде обычно не
 *     реализуют: здесь они нужны, чтобы увидеть каждый шаг жизненного цикла в журнале.</li>
 * </ul>
 */
@Service
public class AccountServiceImpl
        implements AccountService, BeanNameAware, ApplicationStartupAware, InitializingBean, DisposableBean {

    private static final String CONSTRUCTOR_LOAD = "constructor";

    private final AccountRepository accounts;

    private String beanName = "accountServiceImpl";

    private ApplicationStartup applicationStartup = ApplicationStartup.DEFAULT;

    /**
     * Создаёт сервис. Зависимость уже передана, callbacks жизненного цикла ещё не вызывались.
     *
     * @param accounts            репозиторий счетов
     * @param practiceProperties  {@code constructor} в {@code constructor-load} — вызвать метод {@code findById()}
     *                            из конструктора; любое другое значение оставляет конструктор без запроса к базе
     */
    public AccountServiceImpl(
            AccountRepository accounts,
            PracticeProperties practiceProperties) {

        this.accounts = accounts;

        BeanSteps.commit(beanName, getClass(), "constructor",
                "AccountRepository type=" + accounts.getClass().getSimpleName());

        if (CONSTRUCTOR_LOAD.equals(practiceProperties.getConstructorLoad())) {
            loadAccountsFromConstructor();
        }
    }

    /**
     * Ошибочный путь шага 4: бизнес-метод вызывается через {@code this}, минуя proxy.
     */
    private void loadAccountsFromConstructor() {
        AccountResponse account = this.findById(1);
        BeanSteps.commit(beanName, getClass(), "constructor-load",
                "accountId=" + account.id());
    }

    /**
     * Запоминает имя bean, которое контейнер дал этому объекту.
     *
     * @param name имя в {@code ApplicationContext}
     */
    @Override
    public void setBeanName(String name) {
        this.beanName = name;
        BeanSteps.commit(name, getClass(), "setBeanName", "");
    }

    /**
     * Принимает объект {@code ApplicationStartup}, чтобы метод с {@code @PostConstruct} открыл свой шаг запуска.
     *
     * @param applicationStartup трекер запуска контекста
     */
    @Override
    public void setApplicationStartup(ApplicationStartup applicationStartup) {
        this.applicationStartup = applicationStartup;
        BeanSteps.commit(beanName, getClass(), "setApplicationStartup", "");
    }

    /**
     * Проверяет, что Flyway уже заполнил таблицу счетов.
     *
     * <ul>
     *     <li>шаг называется {@code demo.account-service.post-construct}, без префикса {@code spring.*};</li>
     *     <li>{@code @Transactional} здесь не сработал бы: proxy ещё не создан, вызов идёт на исходный объект.</li>
     * </ul>
     */
    @PostConstruct
    void warmAccountTable() {
        StartupStep step = applicationStartup.start("demo.account-service.post-construct");
        step.tag("beanName", beanName);
        try {
            // Flyway выполнил миграции раньше прикладных bean.
            // Строка из V2 уже в таблице, поэтому findById не падает на пустой базе.
            long rows = accounts.findById(1).isPresent() ? 1 : 0;
            BeanSteps.commit(beanName, getClass(), "postConstruct", "seedRowsChecked=" + rows);
        } finally {
            step.end();
        }
    }

    /**
     * Второй callback инициализации: метод {@code afterPropertiesSet()} после метода с {@code @PostConstruct}.
     */
    @Override
    public void afterPropertiesSet() {
        BeanSteps.commit(beanName, getClass(), "afterPropertiesSet", "");
    }

    /**
     * Читает счёт в транзакции только для чтения.
     *
     * <ul>
     *     <li>метод вызывается через proxy, поэтому транзакцию уже открыл {@code TransactionInterceptor};</li>
     *     <li>пользовательский класс {@link TransactionJfrSynchronization} создаёт объекты {@code TransactionStepEvent} на фазах {@code commit};</li>
     *     <li>нет строки — HTTP 404.</li>
     * </ul>
     *
     * @param id номер счёта
     * @return счёт в формате ответа
     */
    @Override
    @Transactional(readOnly = true)
    public AccountResponse findById(long id) {
        boolean txActive = TransactionSynchronizationManager.isActualTransactionActive();
        TransactionSteps.commit("methodEnter", "AccountServiceImpl.findById",
                "id=" + id + " txActive=" + txActive);

        // Транзакция открыта только если вызов пришёл через proxy.
        // Callback commit вешаем только в этом случае.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionJfrSynchronization("AccountServiceImpl.findById"));
        }

        return accounts.findById(id)
                .map(account -> new AccountResponse(
                        account.id(),
                        account.ownerName(),
                        account.balance()))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "account " + id + " not found"));
    }

    /**
     * {@code @PreDestroy}: контейнер начал остановку bean.
     */
    @PreDestroy
    void onPreDestroy() {
        BeanSteps.commit(beanName, getClass(), "preDestroy", "");
    }

    /**
     * Метод {@code DisposableBean.destroy()} сразу после метода с {@code @PreDestroy}.
     */
    @Override
    public void destroy() {
        BeanSteps.commit(beanName, getClass(), "destroy", "");
    }
}
