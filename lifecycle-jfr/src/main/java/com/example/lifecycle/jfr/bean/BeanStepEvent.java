package com.example.lifecycle.jfr.bean;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;

/**
 * Класс, который хранит одно событие callback жизненного цикла bean в конкретный момент времени.
 * Событие инициирует пользовательский класс {@link BeanSteps}. Этот объект потом читает Java Flight Recorder.
 *
 * <ul>
 *     <li>значение {@code constructor} в поле {@code step} — конструктор, методы {@code Aware} и {@code @PostConstruct} ещё не вызывались;</li>
 *     <li>значение {@code populateBean} в поле {@code step} — заполнение полей после конструктора.
 *     Метода {@code populateBean()} в этом классе нет.
 *     Его вызывает Spring: {@code AbstractAutowireCapableBeanFactory.populateBean()}.
 *     Событие ставит {@link LifecycleTraceProcessor#postProcessProperties};</li>
 *     <li>значение {@code setBeanName} — метод {@code BeanNameAware.setBeanName()};</li>
 *     <li>значение {@code postProcessBeforeInitialization} — метод {@code BeanPostProcessor.postProcessBeforeInitialization()};</li>
 *     <li>значение {@code postConstruct} — метод с {@code @PostConstruct};</li>
 *     <li>значение {@code afterPropertiesSet} — метод {@code InitializingBean.afterPropertiesSet()};</li>
 *     <li>значение {@code postProcessAfterInitialization} — метод {@code BeanPostProcessor.postProcessAfterInitialization()}, здесь появляется транзакционный proxy;</li>
 *     <li>значение {@code preDestroy} — метод с {@code @PreDestroy} или метод {@code DisposableBean.destroy()}.</li>
 * </ul>
 */
@Name("com.example.lifecycle.jfr.BeanStep")
@Label("Bean lifecycle step")
@Category({"Lifecycle Demo", "Bean"})
@Description("One Spring bean callback: constructor, aware, post-construct, BPP, destroy")
@StackTrace(true)
public class BeanStepEvent extends Event {

    @Label("Bean name")
    public String beanName;

    @Label("Step")
    public String step;

    @Label("Bean type")
    public String beanType;

    @Label("Detail")
    public String detail;

    @Label("Virtual thread")
    public boolean virtualThread;
}
