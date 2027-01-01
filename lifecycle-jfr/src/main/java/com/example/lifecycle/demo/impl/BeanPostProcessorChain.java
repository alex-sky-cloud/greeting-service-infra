package com.example.lifecycle.demo.impl;

import com.example.lifecycle.jfr.bean.LifecycleTraceProcessor;

import com.example.lifecycle.demo.StartupReport;
import com.example.lifecycle.demo.StartupReportKey;
import com.example.lifecycle.demo.properties.StartupProperties;
import org.springframework.aop.Advisor;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.AbstractBeanFactory;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Печатает после старта, какие {@code BeanPostProcessor} вызывает контейнер и в каком порядке.
 *
 * <ul>
 *     <li>порядок списка — это порядок вызова {@code BeanPostProcessor.postProcessBeforeInitialization()} и
 *     {@code BeanPostProcessor.postProcessAfterInitialization()} для каждого bean;</li>
 *     <li>по списку видно, почему метод с {@code @PostConstruct} идёт после {@code LifecycleTraceProcessor}:
 *     {@code CommonAnnotationBeanPostProcessor} стоит ниже и вызывает {@code @PostConstruct}
 *     в {@code CommonAnnotationBeanPostProcessor.postProcessBeforeInitialization()};</li>
 *     <li>для proxy печатаются advisors: по ним видно, кто обернул bean и зачем;</li>
 *     <li>этот класс отвечает за ключ {@link StartupReportKey#BEAN_POST_PROCESSOR_CHAIN};</li>
 *     <li>чтобы добавить другой тип отчёта, этот класс не меняйте: новая константа в {@link StartupReportKey},
 *     строка в {@code application.yml} и новый класс-{@link StartupReport}.</li>
 * </ul>
 */
@Component
public class BeanPostProcessorChain implements StartupReport {

    private final ConfigurableApplicationContext context;

    private final StartupProperties startupProperties;

    /**
     * Сохраняет контекст и список bean, у которых нужно напечатать advisors.
     *
     * @param context            текущий {@code ApplicationContext}
     * @param startupProperties  имена bean из {@code lifecycle.startup.proxied-beans}
     */
    public BeanPostProcessorChain(
            ConfigurableApplicationContext context,
            StartupProperties startupProperties) {

        this.context = context;
        this.startupProperties = startupProperties;
    }

    /**
     * Ключ этого отчёта.
     *
     * @return {@link StartupReportKey#BEAN_POST_PROCESSOR_CHAIN}
     */
    @Override
    public StartupReportKey getKey() {
        return StartupReportKey.BEAN_POST_PROCESSOR_CHAIN;
    }

    /**
     * Печатает цепочку {@code BeanPostProcessor} и advisors у бинов демонстрации.
     */
    @Override
    public void print() {

        AbstractBeanFactory factory = (AbstractBeanFactory) context.getBeanFactory();

        System.out.println();
        System.out.println("=== BeanPostProcessor: порядок вызова ===");

        int position = 1;

        for (BeanPostProcessor processor : factory.getBeanPostProcessors()) {

            System.out.println("[bpp] " + position + ". " + processor.getClass().getName());
            position++;
        }

        System.out.println();
        System.out.println("=== Прокси и advisors ===");

        for (String beanName : startupProperties.getProxiedBeans()) {

            printAdvisors(beanName, context.getBean(beanName));
        }

        System.out.println();
    }

    /**
     * Печатает класс bean и, если это AOP-proxy, его advisors.
     *
     * @param beanName имя bean
     * @param bean     объект из контекста
     */
    private void printAdvisors(String beanName, Object bean) {

        System.out.println("[proxy] " + beanName + "  class=" + bean.getClass().getName());

        // Если объект не Advised, BeanPostProcessor не создавали AOP-proxy.
        // Печатаем это явно, чтобы не искать advisors там, где их нет.
        if (!(bean instanceof Advised advised)) {
            System.out.println("[proxy]     не AOP-прокси");
            return;
        }

        System.out.println("[proxy]     target=" + advised.getTargetSource().getTargetClass().getName());

        for (Advisor advisor : advised.getAdvisors()) {

            System.out.println("[proxy]     advisor=" + advisor.getClass().getName()
                    + "  advice=" + advisor.getAdvice().getClass().getName());
        }
    }
}
