package com.example.lifecycle.jfr;

import com.example.lifecycle.practice.PaymentGatewayProperties;
import com.example.lifecycle.practice.PaymentRetryProperties;
import org.flywaydb.core.Flyway;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * {@code BeanPostProcessor} только для бинов, которые нужны в разборе жизненного цикла.
 *
 * <ul>
 *     <li>на шаге {@code populateBean} пишет {@code populateBean}: этот метод вызывают только
 *     {@code InstantiationAwareBeanPostProcessor}, обычный {@code BeanPostProcessor} сюда не попадает;</li>
 *     <li>до инициализации пишет {@code postProcessBeforeInitialization};</li>
 *     <li>после инициализации пишет {@code postProcessAfterInitialization} и класс объекта: у {@code @Transactional}
 *     сервиса здесь уже CGLIB-прокси;</li>
 *     <li>остальные бины контейнера пропускает, чтобы запись JFR не заполнялась сотнями служебных имён.</li>
 * </ul>
 *
 * <p>Условие записи:</p>
 * <ul>
 *     <li>имя бина из списка {@code accountServiceImpl}, {@code jdbcAccountRepository}, {@code paymentRepository},
 *     {@code entityManagerFactory}, {@code transactionManager} и соседних;</li>
 *     <li>или тип {@code DataSource}, {@code Flyway}, {@code PlatformTransactionManager}, {@code JdbcOperations}.</li>
 * </ul>
 */
@Component
public class LifecycleTraceProcessor implements InstantiationAwareBeanPostProcessor {

    /**
     * Шаг заполнения свойств после конструктора и до {@code Aware}.
     *
     * <p>Контейнер вызывает этот метод из {@code populateBean}. Обычный {@code BeanPostProcessor} без
     * {@code InstantiationAwareBeanPostProcessor} сюда не попадает.</p>
     *
     * @param propertyValues свойства, которые контейнер собирается записать
     * @param bean           созданный объект
     * @param beanName       имя бина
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
     * Шаг до {@code @PostConstruct} и {@code afterPropertiesSet}.
     *
     * @param bean     созданный объект
     * @param beanName имя бина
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
     * Шаг после инициализации. Здесь {@code AccountServiceImpl} уже обёрнут транзакционным прокси.
     *
     * @param bean     объект после инициализации, возможно прокси
     * @param beanName имя бина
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
                || bean instanceof PaymentGatewayProperties) {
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
     * Короткое имя в журнале для {@link PaymentRetryProperties}: у {@code @EnableConfigurationProperties}
     * служебное имя bean длиннее.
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
        return beanName;
    }

    /**
     * Различает AOP-прокси и CGLIB-подкласс {@code @Configuration}.
     *
     * <ul>
     *     <li>AOP-прокси ({@link Advised}) создают BPP, стоящие в цепочке раньше этого класса;</li>
     *     <li>подкласс {@code @Configuration} создал {@code ConfigurationClassPostProcessor} ещё на этапе
     *     определений, поэтому конструктор уже был вызван у CGLIB-класса.</li>
     * </ul>
     *
     * @param bean объект
     * @return короткое пояснение или пустая строка
     */
    private String proxyDetail(Object bean) {
        // AOP-прокси: @Transactional сервис или @Repository с трансляцией исключений.
        if (bean instanceof Advised) {
            return "aopProxy=" + bean.getClass().getSimpleName();
        }

        // Не прокси, а подкласс, который подменил класс в BeanDefinition.
        if (bean.getClass().getName().contains("$$SpringCGLIB$$")) {
            return "configurationSubclass=" + bean.getClass().getSimpleName();
        }
        return "";
    }
}
