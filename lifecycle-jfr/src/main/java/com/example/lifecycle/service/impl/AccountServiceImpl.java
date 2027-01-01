package com.example.lifecycle.service.impl;

import com.example.lifecycle.jfr.bean.LifecycleTraceProcessor;
import com.example.lifecycle.jfr.transaction.TransactionStepEvent;

import com.example.lifecycle.domain.dto.AccountResponse;
import com.example.lifecycle.jfr.bean.BeanSteps;
import com.example.lifecycle.jfr.transaction.TransactionJfrSynchronization;
import com.example.lifecycle.jfr.transaction.TransactionSteps;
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
 *     <li>конструктор {@code AccountServiceImpl} только сохраняет {@link AccountRepository},
 *     то есть proxy {@code JdbcAccountRepository}. Запрос к базе из конструктора не вызывают;</li>
 *     <li>метод {@code AbstractAutowireCapableBeanFactory.populateBean()} в Spring заполняет свойства.
 *     Этого метода нет в {@code AccountServiceImpl}.
 *     Из {@code populateBean()} IoC-контейнер вызывает {@code LifecycleTraceProcessor.postProcessProperties()}.
 *     Этот метод вызывает {@code BeanSteps.commit()} со шагом {@code populateBean};</li>
 *     <li>метод {@code AccountServiceImpl.setBeanName()} по интерфейсу {@code BeanNameAware};</li>
 *     <li>метод {@code AccountServiceImpl.setApplicationStartup()} по интерфейсу {@code ApplicationStartupAware}.
 *     Его вызывает {@code ApplicationContextAwareProcessor.postProcessBeforeInitialization()};</li>
 *     <li>метод {@link com.example.lifecycle.jfr.bean.LifecycleTraceProcessor#postProcessBeforeInitialization} —
 *     пользовательский {@code BeanPostProcessor}, не метод этого сервиса;</li>
 *     <li>метод {@code AccountServiceImpl.warmAccountTable()} с {@code @PostConstruct} —
 *     проверка, что Flyway уже заполнил таблицу;</li>
 *     <li>метод {@code AccountServiceImpl.afterPropertiesSet()} по интерфейсу {@code InitializingBean};</li>
 *     <li>метод {@link com.example.lifecycle.jfr.bean.LifecycleTraceProcessor#postProcessAfterInitialization} —
 *     пользовательский {@code BeanPostProcessor}, не метод этого сервиса.
 *     Транзакционный proxy {@code AccountServiceImpl$$SpringCGLIB$$0} создаёт
 *     {@code AnnotationAwareAspectJAutoProxyCreator.postProcessAfterInitialization()};</li>
 *     <li>метод {@code AccountServiceImpl.findById()} — {@code @Transactional} и JDBC;</li>
 *     <li>метод {@code AccountServiceImpl.onPreDestroy()} с {@code @PreDestroy}
 *     и метод {@code AccountServiceImpl.destroy()} по интерфейсу {@code DisposableBean} —
 *     остановка контекста.</li>
 * </ol>
 *
 * <ul>
 *     <li>интерфейсы {@code BeanNameAware}, {@code InitializingBean}, {@code DisposableBean}
 *     в рабочем коде обычно не реализуют. Здесь они нужны, чтобы увидеть каждый шаг в строке {@code [lifecycle]}:</li>
 *     <li>{@code BeanNameAware} — контейнер вызывает {@code AccountServiceImpl.setBeanName()}
 *     и передаёт имя bean из {@code BeanDefinition};</li>
 *     <li>{@code InitializingBean} — контейнер вызывает {@code AccountServiceImpl.afterPropertiesSet()}
 *     после {@code AccountServiceImpl.warmAccountTable()} с {@code @PostConstruct};</li>
 *     <li>{@code DisposableBean} — контейнер вызывает {@code AccountServiceImpl.destroy()}
 *     после {@code AccountServiceImpl.onPreDestroy()} с {@code @PreDestroy}, когда контекст останавливается.</li>
 * </ul>
 */
@Service
public class AccountServiceImpl
        implements
        AccountService,
        BeanNameAware,
        ApplicationStartupAware,
        InitializingBean,
        DisposableBean {

    /**
     * Репозиторий, через который сервис читает строки таблицы {@code accounts}.
     *
     * <ul>
     *     <li>конструктор {@code AccountServiceImpl} получает аргумент типа {@link AccountRepository}.
     *     В аргументе лежит proxy {@code JdbcAccountRepository};</li>
     *     <li>конструктор записывает этот аргумент в данное поле и больше его не меняет;</li>
     *     <li>{@code AccountServiceImpl.findById()} и {@code AccountServiceImpl.warmAccountTable()}
     *     вызывают {@code AccountRepository.findById()} у объекта из этого поля.</li>
     * </ul>
     */
    private final AccountRepository accounts;

    /**
     * Имя этого объекта в {@code ApplicationContext}, например {@code accountServiceImpl}.
     *
     * <ul>
     *     <li>в конструкторе метод {@code AccountServiceImpl.setBeanName()} ещё не вызывался.
     *     Поэтому в поле заранее стоит строка {@code accountServiceImpl},
     *     и {@link BeanSteps#commit(String, Class, String, String)} в конструкторе уже может её напечатать;</li>
     *     <li>после конструктора контейнер вызывает {@code AccountServiceImpl.setBeanName()}
     *     по интерфейсу {@code BeanNameAware} и передаёт имя из {@code BeanDefinition};</li>
     *     <li>{@code AccountServiceImpl.setBeanName()} записывает этот аргумент в данное поле;</li>
     *     <li>дальше это имя уходит в {@code BeanSteps.commit()} и в тег шага
     *     {@code demo.account-service.post-construct}.</li>
     * </ul>
     */
    private String beanName = "accountServiceImpl";

    /**
     * Объект {@code ApplicationStartup}, через который этот сервис открывает свой шаг запуска в JFR.
     *
     * <ul>
     *     <li>сразу после конструктора в поле лежит {@code ApplicationStartup.DEFAULT}.
     *     Эта реализация ничего не пишет в Java Flight Recorder;</li>
     *     <li>в {@code LifecycleJfrApplication.main()} создают {@code FlightRecorderApplicationStartup}
     *     и кладут его в {@code SpringApplication} методом {@code setApplicationStartup()}.
     *     Затем тот же объект оказывается в {@code ApplicationContext};</li>
     *     <li>класс {@code AccountServiceImpl} реализует {@code ApplicationStartupAware}.
     *     Поэтому {@code ApplicationContextAwareProcessor.postProcessBeforeInitialization()}
     *     берёт {@code FlightRecorderApplicationStartup} из {@code ApplicationContext}
     *     и передаёт его аргументом в {@code AccountServiceImpl.setApplicationStartup()};</li>
     *     <li>{@code AccountServiceImpl.setApplicationStartup()} записывает этот аргумент в данное поле.
     *     {@code ApplicationStartup.DEFAULT} в поле больше не лежит;</li>
     *     <li>позже {@code AccountServiceImpl.warmAccountTable()} вызывает
     *     {@code applicationStartup.start("demo.account-service.post-construct")}.
     *     {@code FlightRecorderApplicationStartup} создаёт объект {@code FlightRecorderStartupEvent}.</li>
     * </ul>
     */
    private ApplicationStartup applicationStartup = ApplicationStartup.DEFAULT;

    /**
     * Создаёт сервис. Конструктор только сохраняет репозиторий в поле.
     * Callbacks жизненного цикла (методы, которые Spring вызывает сам после конструктора:
     * {@code AccountServiceImpl.setBeanName()}, {@code AccountServiceImpl.setApplicationStartup()},
     * {@code AccountServiceImpl.warmAccountTable()} с {@code @PostConstruct},
     * {@code AccountServiceImpl.afterPropertiesSet()}) и запросы к базе ещё не вызывались.
     *
     * @param accounts репозиторий счетов
     */
    public AccountServiceImpl(AccountRepository accounts) {
        this.accounts = accounts;

        BeanSteps.commit(
                beanName,
                getClass(),
                "constructor",
                "A" + "ccountRepository type=" + accounts.getClass().getSimpleName()
        );
    }

    /**
     * Запоминает имя bean, которое контейнер дал этому объекту.
     *
     * @param name имя в {@code ApplicationContext}
     */
    @Override
    public void setBeanName(String name) {
        this.beanName = name;
        BeanSteps.commit(
                name,
                getClass(),
                "setBeanName",
                ""
        );
    }

    /**
     * Записывает в поле {@code applicationStartup} тот {@code FlightRecorderApplicationStartup},
     * который лежит в {@code ApplicationContext}.
     *
     * <ul>
     *     <li>вызывает {@code ApplicationContextAwareProcessor.postProcessBeforeInitialization()},
     *     потому что класс реализует {@code ApplicationStartupAware};</li>
     *     <li>после этого {@code AccountServiceImpl.warmAccountTable()} может открыть шаг
     *     {@code demo.account-service.post-construct}.</li>
     * </ul>
     *
     * @param applicationStartup {@code FlightRecorderApplicationStartup} из {@code ApplicationContext}
     */
    @Override
    public void setApplicationStartup(ApplicationStartup applicationStartup) {
        this.applicationStartup = applicationStartup;
        BeanSteps.commit(
                beanName,
                getClass(),
                "setApplicationStartup",
                ""
        );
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
     *     <li>вызов идёт через proxy, поэтому {@code TransactionInterceptor} уже открыл transaction;</li>
     *     <li>{@code TransactionSteps.commit()} показывает вход в метод:
     *     создаёт объект {@code TransactionStepEvent} и печатает сообщение
     *     {@code [tx] methodEnter  method=AccountServiceImpl.findById}.
     *     Java Flight Recorder потом читает этот объект;</li>
     *     <li>{@code TransactionSynchronizationManager.registerSynchronization()}
     *     вешает пользовательский класс {@code TransactionJfrSynchronization} на эту transaction.
     *     Вызов есть только если Spring уже открыл synchronization: иначе вешать некуда;</li>
     *     <li>{@code TransactionJfrSynchronization} нужен, чтобы показать {@code commit} после {@code return}.
     *     Spring вызывает {@code TransactionJfrSynchronization.beforeCommit()},
     *     {@code TransactionJfrSynchronization.afterCommit()}
     *     и {@code TransactionJfrSynchronization.afterCompletion()};</li>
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

        // Synchronization есть только если вызов пришёл через proxy и transaction уже открыта.
        // Тогда Spring после return вызовет TransactionJfrSynchronization на commit.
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
