package com.example.lifecycle.practice.report;

import com.example.lifecycle.demo.StartupReport;
import com.example.lifecycle.demo.StartupReportKey;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Этот класс предназначен для того, чтобы показать, какой класс записан в {@code BeanDefinition}
 * и какой объект лежит в IoC-контейнере.
 *
 * <ul>
 *     <li>нужен для шагов 2 и 3: у {@code @Configuration} в определении уже CGLIB-подкласс, а у сервиса подкласс
 *     появляется только как AOP-proxy после шага 9;</li>
 *     <li>этот класс отвечает за ключ {@link StartupReportKey#PRACTICE};</li>
 *     <li>чтобы добавить другой тип отчёта, этот класс не меняйте: новая константа в {@link StartupReportKey},
 *     строка в {@code application.yml} и новый класс-{@link StartupReport}.</li>
 * </ul>
 */
@Component
public class PracticeReport implements StartupReport {

    private final ConfigurableApplicationContext context;

    /**
     * Сохраняет контекст, чтобы прочитать определения и singleton.
     *
     * @param context текущий {@code ApplicationContext}
     */
    public PracticeReport(ConfigurableApplicationContext context) {

        this.context = context;
    }

    /**
     * Ключ этого отчёта.
     *
     * @return {@link StartupReportKey#PRACTICE}
     */
    @Override
    public StartupReportKey getKey() {
        return StartupReportKey.PRACTICE;
    }

    /**
     * Печатает определения и факт наличия AOP-proxy у сервисов из конспекта.
     */
    @Override
    public void print() {

        ConfigurableListableBeanFactory factory = context.getBeanFactory();

        System.out.println();
        System.out.println("=== Практика: BeanDefinition и singleton ===");

        printDefinition(factory, "dataSourceProbeConfig");
        printDefinition(factory, "accountServiceImpl");
        printDefinition(factory, "orderService");
        printDefinition(factory, "plainReportFormatter");
        printDefinition(factory, "customerDao");
        printDefinition(factory, "notificationService");
        printDefinition(factory, "tariffService");

        printSingleton("accountServiceImpl", context.getBean("accountServiceImpl"));
        printSingleton("orderService", context.getBean("orderService"));
        printSingleton("plainReportFormatter", context.getBean("plainReportFormatter"));
        printSingleton("customerDao", context.getBean("customerDao"));
        printSingleton("notificationService", context.getBean("notificationService"));
        printSingleton("tariffService", context.getBean("tariffService"));
        System.out.println();
    }

    /**
     * Печатает класс, записанный в {@code BeanDefinition}.
     *
     * @param factory  фабрика бинов
     * @param beanName имя bean
     */
    private void printDefinition(ConfigurableListableBeanFactory factory, String beanName) {

        BeanDefinition definition = factory.getBeanDefinition(beanName);

        System.out.println("[practice] BeanDefinition " + beanName
                + "  beanClass=" + simpleName(definition.getBeanClassName()));
    }

    /**
     * Печатает класс singleton и, AOP-proxy это или нет.
     *
     * @param beanName имя bean
     * @param bean     объект из контейнера
     */
    private void printSingleton(String beanName, Object bean) {

        String advised;

        if (bean instanceof Advised) {
            advised = "true";
        } else {
            advised = "false";
        }

        System.out.println("[practice] singleton " + beanName
                + "  class=" + bean.getClass().getSimpleName()
                + "  advised=" + advised);
    }

    /**
     * Короткое имя класса без пакета.
     *
     * @param typeName полное имя или {@code null}
     * @return простое имя
     */
    private static String simpleName(String typeName) {

        if (typeName == null) {
            return "null";
        }

        int cut = typeName.lastIndexOf('.');

        if (cut < 0) {
            return typeName;
        }

        return typeName.substring(cut + 1);
    }
}
