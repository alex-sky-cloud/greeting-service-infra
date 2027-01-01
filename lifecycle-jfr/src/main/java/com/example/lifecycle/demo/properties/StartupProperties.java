package com.example.lifecycle.demo.properties;

import com.example.lifecycle.jfr.bean.BeanStepEvent;

import com.example.lifecycle.demo.StartupReport;
import com.example.lifecycle.demo.StartupReportKey;
import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Настройки стартовых отчётов из {@code application.yml}.
 *
 * <ul>
 *     <li>список {@code reports} — ключи {@link StartupReportKey} в том порядке, в каком блоки должны появиться в консоли;</li>
 *     <li>значения из {@code Environment} записывает
 *     {@code ConfigurationPropertiesBindingPostProcessor.postProcessBeforeInitialization()} на шаге 7;</li>
 *     <li>явный конструктор нужен только журналу жизненного цикла: без него шаг 4 этого объекта в журнал не попадёт;</li>
 *     <li>чтобы добавить новый тип отчёта, константу добавьте в {@link StartupReportKey},
 *     ту же константу — в {@code lifecycle.startup.reports}, и создайте класс-{@link StartupReport};</li>
 *     <li>этот класс свойств менять не нужно: новый ключ попадёт в список сам.</li>
 * </ul>
 */
@ConfigurationProperties("lifecycle.startup")
public class StartupProperties {

    public static final String BEAN_LOG_NAME = "startupProperties";

    private List<StartupReportKey> reports = new ArrayList<>();

    private List<String> proxiedBeans = new ArrayList<>();

    /**
     * Явный конструктор нужен только для журнала жизненного цикла.
     * <ul>
     *     <li>у класса с {@code @ConfigurationProperties} свой конструктор обычно не пишут:
     *     IoC-контейнер создаёт объект конструктором по умолчанию;</li>
     *     <li>затем обработчик {@code ConfigurationPropertiesBindingPostProcessor} на шаге 7,
     *     в методе {@code postProcessBeforeInitialization()}, копирует значения из yaml в поля через setter-методы;</li>
     *     <li>здесь конструктор написан явно, чтобы в момент создания объекта (шаг 4)
     *     вызвать {@link BeanSteps#commit(String, Class, String, String)} и показать, что yaml ещё не скопирован.
     *     Списки в этот момент ещё пустые.</li>
     * </ul>
     */
    public StartupProperties() {
        // Пользовательский класс BeanSteps методом commit() создаёт объект BeanStepEvent и печатает строку [lifecycle].
        // Без этого вызова шаг 4 не попадёт в журнал и в файл .jfr.
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "constructor",
                "reports=" + reports
                        + " proxiedBeans=" + proxiedBeans);
    }

    /**
     * Ключи отчётов в порядке печати.
     *
     * @return список из {@code lifecycle.startup.reports}
     */
    public List<StartupReportKey> getReports() {
        return reports;
    }

    /**
     * Записывает ключи из yaml.
     *
     * @param reports ключи {@link StartupReportKey} в нужном порядке
     */
    public void setReports(List<StartupReportKey> reports) {
        this.reports = List.copyOf(reports);
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "setReports",
                "reports=" + this.reports);
    }

    /**
     * Имена bean, у которых отчёт {@code BEAN_POST_PROCESSOR_CHAIN} печатает advisors.
     *
     * @return список из {@code lifecycle.startup.proxied-beans}
     */
    public List<String> getProxiedBeans() {
        return proxiedBeans;
    }

    /**
     * Записывает имена bean из yaml.
     *
     * @param proxiedBeans имена bean для печати advisors
     */
    public void setProxiedBeans(List<String> proxiedBeans) {
        this.proxiedBeans = List.copyOf(proxiedBeans);
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "setProxiedBeans",
                "proxiedBeans=" + this.proxiedBeans);
    }
}
