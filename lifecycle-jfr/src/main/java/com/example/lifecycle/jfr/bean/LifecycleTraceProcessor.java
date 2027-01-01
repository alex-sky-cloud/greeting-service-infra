package com.example.lifecycle.jfr.bean;

import com.example.lifecycle.config.DataSourceProbe;
import com.example.lifecycle.demo.properties.DemoProperties;
import com.example.lifecycle.demo.properties.StartupProperties;
import com.example.lifecycle.practice.properties.PaymentGatewayProperties;
import com.example.lifecycle.practice.properties.PaymentRetryProperties;
import org.flywaydb.core.Flyway;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * Этот класс предназначен для того, чтобы для выбранных bean показать шаг жизненного цикла:
 * заполнение свойств, обработку до инициализации и обработку после инициализации.
 *
 * <ul>
 *     <li>метод {@code LifecycleTraceProcessor.postProcessProperties()} создаёт объект {@code BeanStepEvent}
 *     со значением шага {@code populateBean}.
 *     Метода {@code populateBean()} в этом классе нет.
 *     Его вызывает Spring: {@code AbstractAutowireCapableBeanFactory.populateBean()}
 *     в пакете {@code org.springframework.beans.factory.support}.
 *     Из {@code populateBean()} контейнер вызывает {@code InstantiationAwareBeanPostProcessor.postProcessProperties()}.
 *     Обычный {@code BeanPostProcessor} без {@code InstantiationAwareBeanPostProcessor} сюда не попадает;</li>
 *     <li>метод {@code LifecycleTraceProcessor.postProcessBeforeInitialization()} создаёт объект {@code BeanStepEvent}
 *     до инициализации;</li>
 *     <li>метод {@code LifecycleTraceProcessor.postProcessAfterInitialization()} создаёт объект {@code BeanStepEvent}
 *     после инициализации и указывает класс объекта:
 *     у сервиса с {@code @Transactional} здесь уже CGLIB-proxy;</li>
 *     <li>остальные bean контейнера пропускает, чтобы запись JFR не заполнялась сотнями служебных имён.</li>
 *     <li>в запись попадает имя bean из списка {@code accountServiceImpl}, {@code jdbcAccountRepository} и соседних
 *     или тип {@code DataSource}, {@code Flyway}, {@code PlatformTransactionManager}, {@code JdbcOperations};</li>
 *     <li>классы свойств {@link DemoProperties} и {@link StartupProperties} тоже попадают в запись:
 *     у {@code @EnableConfigurationProperties} служебное имя bean длиннее,
 *     в строку {@code [lifecycle]} идёт короткое имя из {@code BEAN_LOG_NAME}.</li>
 * </ul>
 */
@Component
public class LifecycleTraceProcessor implements InstantiationAwareBeanPostProcessor {

    /**
     * Шаг заполнения свойств после конструктора и до методов {@code Aware}.
     *
     * <ul>
     *     <li>контейнер вызывает этот метод из {@code AbstractAutowireCapableBeanFactory.populateBean()}
     *     в пакете {@code org.springframework.beans.factory.support};</li>
     *     <li>обычный {@code BeanPostProcessor} без {@code InstantiationAwareBeanPostProcessor} сюда не попадает.</li>
     * </ul>
     *
     * @param propertyValues свойства, которые контейнер собирается записать
     * @param bean           созданный объект
     * @param beanName       имя bean
     * @return те же свойства, без изменений
     */
    @Override
    public PropertyValues postProcessProperties(PropertyValues propertyValues, Object bean, String beanName) {
        if (interesting(bean, beanName)) {
            BeanSteps.commit(logName(bean, beanName), bean.getClass(), "populateBean", "");
        }
        return propertyValues;
    }

    /**
     * Шаг до метода с {@code @PostConstruct} и метода {@code afterPropertiesSet()}.
     *
     * @param bean     созданный объект
     * @param beanName имя bean
     * @return тот же объект, без замены
     */
    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (interesting(bean, beanName)) {
            BeanSteps.commit(logName(bean, beanName), bean.getClass(), "postProcessBeforeInitialization", "");
        }
        return bean;
    }

    /**
     * Шаг после инициализации. Здесь объект {@code AccountServiceImpl} уже обёрнут транзакционным proxy.
     *
     * @param bean     объект после инициализации, возможно proxy
     * @param beanName имя bean
     * @return тот же объект
     */
    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (interesting(bean, beanName)) {
            String detail = proxyDetail(bean);
            BeanSteps.commit(logName(bean, beanName), bean.getClass(), "postProcessAfterInitialization", detail);
        }
        return bean;
    }

    /**
     * Оставляет в записи только бины демонстрации и инфраструктуру JDBC.
     *
     * @param bean     объект
     * @param beanName имя
     * @return {@code true}, если шаг нужно писать в JFR
     */
    private boolean interesting(Object bean, String beanName) {
        if (bean instanceof DataSource
                || bean instanceof Flyway
                || bean instanceof PlatformTransactionManager
                || bean instanceof JdbcOperations
                || bean instanceof PaymentRetryProperties
                || bean instanceof PaymentGatewayProperties
                || bean instanceof DemoProperties
                || bean instanceof StartupProperties
                || bean instanceof DataSourceProbe) {
            return true;
        }
        if (bean.getClass().getName().startsWith("com.example.lifecycle.practice.")) {
            return true;
        }
        return switch (beanName) {
            case "accountServiceImpl",
                 "jdbcAccountRepository",
                 "accountController",
                 "paymentServiceImpl",
                 "paymentRepository",
                 "paymentController",
                 "entityManagerFactory",
                 "dataSourceProbeConfig",
                 "concurrentAccountRequests",
                 "flywayInitializer",
                 "transactionManager",
                 "earlyAccountAuditBeanPostProcessor",
                 "providerAccountAuditBeanPostProcessor",
                 "paymentRetryConstructorProbe",
                 "accountReadyLoad",
                 "practiceReport" -> true;
            default -> false;
        };
    }

    /**
     * Короткое имя в журнале для классов с {@code @EnableConfigurationProperties}:
     * служебное имя bean длиннее, чем {@code demoProperties} или {@code paymentRetryProperties}.
     *
     * @param bean     объект
     * @param beanName имя в контейнере
     * @return имя для строки {@code [lifecycle]}
     */
    private String logName(Object bean, String beanName) {
        if (bean instanceof PaymentRetryProperties) {
            return PaymentRetryProperties.BEAN_LOG_NAME;
        }
        if (bean instanceof PaymentGatewayProperties) {
            return PaymentGatewayProperties.BEAN_LOG_NAME;
        }
        if (bean instanceof DemoProperties) {
            return DemoProperties.BEAN_LOG_NAME;
        }
        if (bean instanceof StartupProperties) {
            return StartupProperties.BEAN_LOG_NAME;
        }
        return beanName;
    }

    /**
     * Различает AOP-proxy и CGLIB-подкласс {@code @Configuration}.
     *
     * <ul>
     *     <li>AOP-proxy ({@link Advised}) создают BeanPostProcessor, стоящие в цепочке раньше этого класса;</li>
     *     <li>подкласс {@code @Configuration} создал {@code ConfigurationClassPostProcessor} ещё на этапе
     *     определений, поэтому конструктор уже был вызван у CGLIB-класса.</li>
     * </ul>
     *
     * @param bean объект
     * @return короткое пояснение или пустая строка
     */
    private String proxyDetail(Object bean) {
        // Advised значит, что предыдущий BeanPostProcessor уже создал AOP-proxy.
        // Это @Transactional сервис или @Repository с трансляцией exception.
        if (bean instanceof Advised) {
            return "aopProxy=" + bean.getClass().getSimpleName();
        }

        // $$SpringCGLIB$$ без Advised — не AOP-proxy, а подкласс @Configuration.
        // Класс в BeanDefinition подменили ещё на шаге 2.
        if (bean.getClass().getName().contains("$$SpringCGLIB$$")) {
            return "configurationSubclass=" + bean.getClass().getSimpleName();
        }
        return "";
    }
}
