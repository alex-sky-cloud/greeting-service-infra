package com.example.lifecycle.account;

import com.example.lifecycle.jfr.BeanSteps;
import com.example.lifecycle.jfr.TransactionJfrSynchronization;
import com.example.lifecycle.jfr.TransactionSteps;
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
 * Сервис чтения счёта: на нём виден полный жизненный цикл бина и транзакция.
 *
 * <ol>
 *     <li>конструктор — Spring передаёт {@link AccountRepository};</li>
 *     <li>{@code setBeanName} — {@code BeanNameAware};</li>
 *     <li>{@code setApplicationStartup} — чтобы {@code @PostConstruct} попал в шаги Spring;</li>
 *     <li>{@code BeanPostProcessor.postProcessBeforeInitialization};</li>
 *     <li>{@code @PostConstruct} — проверка, что в таблице уже есть seed;</li>
 *     <li>{@code afterPropertiesSet} — {@code InitializingBean};</li>
 *     <li>{@code BeanPostProcessor.postProcessAfterInitialization} — транзакционный прокси;</li>
 *     <li>запрос {@code findById} — {@code @Transactional} и JDBC;</li>
 *     <li>{@code @PreDestroy} / {@code destroy} — остановка контекста.</li>
 * </ol>
 */
@Service
public class AccountService implements BeanNameAware, ApplicationStartupAware, InitializingBean, DisposableBean {

    private final AccountRepository accounts;

    private String beanName = "accountService";

    private ApplicationStartup applicationStartup = ApplicationStartup.DEFAULT;

    /**
     * Создаёт сервис. Зависимость уже собрана, колбэки жизненного цикла ещё нет.
     *
     * @param accounts репозиторий счетов
     */
    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
        BeanSteps.commit("accountService", getClass(), "constructor", "AccountRepository injected");
    }

    /**
     * Запоминает имя бина, которое контейнер дал этому объекту.
     *
     * @param name имя в {@code ApplicationContext}
     */
    @Override
    public void setBeanName(String name) {
        this.beanName = name;
        BeanSteps.commit(name, getClass(), "setBeanName", "");
    }

    /**
     * Принимает {@code ApplicationStartup}, чтобы шаг {@code @PostConstruct} попал в JFR Spring.
     *
     * @param applicationStartup трекер запуска контекста
     */
    @Override
    public void setApplicationStartup(ApplicationStartup applicationStartup) {
        this.applicationStartup = applicationStartup;
        BeanSteps.commit(beanName, getClass(), "setApplicationStartup", "");
    }

    /**
     * Проверяет, что Flyway уже накатил seed: в таблице есть хотя бы один счёт.
     *
     * <ul>
     *     <li>шаг называется {@code demo.account-service.post-construct}, без префикса {@code spring.*};</li>
     *     <li>запрос здесь без {@code @Transactional}: транзакция демонстрации открывается только в {@link #findById(long)}.</li>
     * </ul>
     */
    @PostConstruct
    void warmAccountTable() {
        StartupStep step = applicationStartup.start("demo.account-service.post-construct");
        step.tag("beanName", beanName);
        try {
            // Seed из V2 должен быть уже в таблице: Flyway отрабатывает раньше пользовательских бинов.
            long rows = accounts.findById(1).isPresent() ? 1 : 0;
            BeanSteps.commit(beanName, getClass(), "postConstruct", "seedRowsChecked=" + rows);
        } finally {
            step.end();
        }
    }

    /**
     * Второй колбэк инициализации после {@code @PostConstruct}.
     */
    @Override
    public void afterPropertiesSet() {
        BeanSteps.commit(beanName, getClass(), "afterPropertiesSet", "");
    }

    /**
     * Читает счёт в транзакции JDBC.
     *
     * <ul>
     *     <li>вход в метод — уже внутри транзакции {@code DataSourceTransactionManager};</li>
     *     <li>{@link TransactionJfrSynchronization} пишет {@code commit} в JFR;</li>
     *     <li>нет строки — {@code 404}.</li>
     * </ul>
     *
     * @param id номер счёта
     * @return счёт
     */
    @Transactional(readOnly = true)
    public Account findById(long id) {
        TransactionSteps.commit("methodEnter", "AccountService.findById", "id=" + id);

        // Колбэки commit привязываем к этой транзакции, не к чужим миграциям Flyway.
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionJfrSynchronization("AccountService.findById"));

        return accounts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "account " + id + " not found"));
    }

    /**
     * {@code @PreDestroy}: контейнер начал остановку бина.
     */
    @PreDestroy
    void onPreDestroy() {
        BeanSteps.commit(beanName, getClass(), "preDestroy", "");
    }

    /**
     * {@code DisposableBean.destroy} сразу после {@code @PreDestroy}.
     */
    @Override
    public void destroy() {
        BeanSteps.commit(beanName, getClass(), "destroy", "");
    }
}
