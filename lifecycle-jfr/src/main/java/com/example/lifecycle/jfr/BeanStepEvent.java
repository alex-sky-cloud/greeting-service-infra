package com.example.lifecycle.jfr;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;

/**
 * Событие JFR на одном callback жизненного цикла bean.
 *
 * <ul>
 *     <li>{@code constructor} — конструктор, Spring ещё не вызвал {@code Aware} и {@code @PostConstruct};</li>
 *     <li>{@code populateBean} — заполнение полей и setter-методов, шаг {@code InstantiationAwareBeanPostProcessor};</li>
 *     <li>{@code setBeanName} — {@code BeanNameAware};</li>
 *     <li>{@code postProcessBeforeInitialization} — {@code BeanPostProcessor} до инициализации;</li>
 *     <li>{@code postConstruct} — {@code @PostConstruct};</li>
 *     <li>{@code afterPropertiesSet} — {@code InitializingBean};</li>
 *     <li>{@code postProcessAfterInitialization} — {@code BeanPostProcessor} после инициализации, здесь появляется транзакционный proxy;</li>
 *     <li>{@code preDestroy} — {@code @PreDestroy} / {@code DisposableBean}.</li>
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
