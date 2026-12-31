package com.example.lifecycle.config;

import com.example.lifecycle.jfr.BeanSteps;

import javax.sql.DataSource;

/**
 * Bean, который получает {@code DataSource} из метода {@code @Bean} класса {@link DataSourceProbeConfig}.
 *
 * <ul>
 *     <li>объект создаёт метод {@code DataSourceProbeConfig.dataSourceProbe()}, не сканирование {@code @Component};</li>
 *     <li>соединение с базой этот класс не открывает.</li>
 * </ul>
 */
public class DataSourceProbe {

    public static final String BEAN_LOG_NAME = "dataSourceProbe";

    /**
     * Принимает {@code DataSource}, который метод {@code @Bean} получил параметром из автоконфигурации.
     *
     * @param dataSource пул Hikari к PostgreSQL
     */
    public DataSourceProbe(DataSource dataSource) {
        // Пользовательский класс BeanSteps методом commit() создаёт объект BeanStepEvent и печатает строку [lifecycle].
        // В детали видно класс DataSource: HikariDataSource из автоконфигурации, не из конструктора @Configuration.
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "constructor",
                "DataSource=" + dataSource.getClass().getName());
    }
}
