package com.example.lifecycle.demo;

/**
 * Ключ отчёта, который печатается после старта.
 *
 * <ul>
 *     <li>порядок ключей задаёт {@code application.yml} в списке {@code lifecycle.startup.reports};</li>
 *     <li>Spring читает этот список в {@link com.example.lifecycle.demo.properties.StartupProperties}
 *     и превращает строки yaml в константы этого enum;</li>
 *     <li>чтобы добавить новый тип отчёта, пользовательский класс {@link ConcurrentAccountRequests} не меняйте.</li>
 * </ul>
 *
 * <ol>
 *     <li>добавьте константу в этот enum;</li>
 *     <li>добавьте ту же константу в {@code lifecycle.startup.reports} в {@code application.yml};</li>
 *     <li>создайте новый класс, который реализует {@link StartupReport} и из {@code StartupReport.getKey()}
 *     возвращает эту константу.</li>
 * </ol>
 */
public enum StartupReportKey {

    /**
     * Блок практики: {@code BeanDefinition} и singleton.
     */
    PRACTICE,

    /**
     * Цепочка {@code BeanPostProcessor} и advisors у proxy.
     */
    BEAN_POST_PROCESSOR_CHAIN
}
