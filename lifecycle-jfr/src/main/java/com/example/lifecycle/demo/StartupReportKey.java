package com.example.lifecycle.demo;

/**
 * Ключ отчёта, который печатается после старта.
 *
 * <p>Порядок ключей задаёт {@code application.yml} в списке {@code lifecycle.startup.reports}.
 * Spring читает этот список в {@link StartupProperties} и превращает строки yaml в константы этого enum.</p>
 *
 * <p>Чтобы добавить новый тип отчёта, {@link ConcurrentAccountRequests} не меняйте.</p>
 *
 * <ol>
 *     <li>добавьте константу в этот enum;</li>
 *     <li>добавьте ту же константу в {@code lifecycle.startup.reports} в {@code application.yml};</li>
 *     <li>создайте новый класс, который реализует {@link StartupReport} и из {@code getKey()} возвращает эту константу.</li>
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
