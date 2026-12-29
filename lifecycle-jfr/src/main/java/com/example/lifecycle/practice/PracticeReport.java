package com.example.lifecycle.practice;

import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * Печатает после старта, какой класс записан в {@code BeanDefinition} и какой объект лежит в контейнере.
 *
 * <p>Нужен для шагов 2 и 3: у {@code @Configuration} в определении уже CGLIB-подкласс, а у сервиса подкласс
 * появляется только как AOP-proxy после шага 9.</p>
 */
@Component
public class PracticeReport implements ApplicationRunner, Ordered {

    private static final int RUNNER_ORDER = 0;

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
     * Печатает определения и факт наличия AOP-proxy у {@code accountServiceImpl}.
     *
     * @param args аргументы командной строки, не используются
     */
    @Override
    public void run(ApplicationArguments args) {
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
     * {@code 0} — раньше {@code BeanPostProcessorChain} и HTTP-клиентов, чтобы строки {@code [practice]}
     * не перемешались с {@code [bpp]} и {@code [demo]}.
     *
     * @return порядок runner
     */
    @Override
    public int getOrder() {
        return RUNNER_ORDER;
    }

    /**
     * Печатает класс, записанный в {@code BeanDefinition}.
     *
     * @param factory  фабрика бинов
     * @param beanName имя бина
     */
    private void printDefinition(ConfigurableListableBeanFactory factory, String beanName) {
        BeanDefinition definition = factory.getBeanDefinition(beanName);
        System.out.println("[practice] BeanDefinition " + beanName
                + "  beanClass=" + simpleName(definition.getBeanClassName()));
    }

    /**
     * Печатает класс singleton и, AOP-proxy это или нет.
     *
     * @param beanName имя бина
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
