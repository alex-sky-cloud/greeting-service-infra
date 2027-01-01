package com.example.lifecycle.config;

import com.example.lifecycle.jfr.bean.BeanSteps;

import javax.sql.DataSource;

  /**
 * Этот класс предназначен для того, чтобы показать: {@code DataSource} из автоконфигурации Spring Boot
 * передают в новый bean аргументом метода {@code @Bean}, а не полем класса {@code @Configuration}.
 *
 * <ul>
 *     <li>объект создаёт метод {@link DataSourceProbeConfig#dataSourceProbe(DataSource)}.
 *     IoC-контейнер передаёт в параметр этого метода уже готовый {@code DataSource}.
 *     {@code DataSourceProbeConfig.dataSourceProbe()} вызывает {@code new DataSourceProbe(dataSource)};</li>
 *     <li>класс не помечен {@code @Component}, потому что иначе сканирование само создало бы bean,
 *     и фабричный метод {@code @Bean} был бы не нужен;</li>
 *     <li>конструктор вызывает {@link BeanSteps#commit(String, Class, String, String)}.
 *     Пользовательский класс {@code BeanSteps} создаёт объект {@code BeanStepEvent}
 *     и печатает сообщение с именем шага и именем bean, например {@code [lifecycle] constructor  bean=dataSourceProbe}.
 *     Java Flight Recorder потом читает этот объект. В детали попадает класс {@code DataSource}, обычно {@code HikariDataSource}.</li>
 * </ul>
 */
public class DataSourceProbe {

    public static final String BEAN_LOG_NAME = "dataSourceProbe";

    /**
     * Вызывает {@link BeanSteps#commit(String, Class, String, String)}, чтобы в строке {@code [lifecycle]}
     * и в объекте {@code BeanStepEvent} был класс параметра {@code dataSource}.
     *
     * @param dataSource {@code DataSource}, который автоконфигурация Spring Boot уже создала
     */
    public DataSourceProbe(DataSource dataSource) {
        // Пользовательский класс BeanSteps методом commit() создаёт объект BeanStepEvent
        // и печатает строку [lifecycle].
        // В детали видно класс DataSource: HikariDataSource из автоконфигурации,
        // не из конструктора @Configuration.
        BeanSteps.commit(
                BEAN_LOG_NAME,
                getClass(),
                "constructor",
                "DataSource=" + dataSource.getClass().getName()
        );
    }
}
