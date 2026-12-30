package com.example.lifecycle.demo;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Настройки стартовых отчётов из {@code application.yml}.
 *
 * <p>Список {@code reports} — ключи {@link StartupReportKey} в том порядке, в каком блоки
 * должны появиться в консоли. Spring сам читает yaml и заполняет этот объект.</p>
 *
 * <p>Чтобы добавить новый тип отчёта, константу добавьте в {@link StartupReportKey},
 * ту же константу — в {@code lifecycle.startup.reports}, и создайте класс-{@link StartupReport}.
 * Этот класс свойств менять не нужно: новый ключ попадёт в список сам.</p>
 */
@ConfigurationProperties("lifecycle.startup")
public class StartupProperties {

    private List<StartupReportKey> reports = new ArrayList<>();

    private List<String> proxiedBeans = new ArrayList<>();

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
    }
}
