package com.example.lifecycle.config;

import com.example.lifecycle.jfr.BeanSteps;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Конфигурация, которая принимает уже готовый {@code DataSource} из автоконфигурации Spring Boot.
 *
 * <ul>
 *     <li>класс помечен {@code @Configuration}, внешний объект в него передают методом {@code @Bean}, не конструктором;</li>
 *     <li>пул {@code DataSource} создаёт {@code DataSourceAutoConfiguration} по {@code spring.datasource} в {@code application.yml};</li>
 *     <li>метод {@code dataSourceProbe()} получает этот {@code DataSource} параметром и создаёт bean {@link DataSourceProbe};</li>
 *     <li>соединение с PostgreSQL здесь не открывают: запрос к базе делают репозитории, когда приходит HTTP.</li>
 * </ul>
 */
@Configuration
public class DataSourceProbeConfig {

    /**
     * Явный конструктор нужен только для журнала шага 2.
     * <ul>
     *     <li>{@code DataSource} в конструктор конфигурации не передают;</li>
     *     <li>на шаге 2 {@code ConfigurationClassPostProcessor} уже записал в {@code BeanDefinition}
     *     CGLIB-подкласс {@code DataSourceProbeConfig$$SpringCGLIB$$0};</li>
     *     <li>конструктор вызывает {@link BeanSteps#commit(String, Class, String, String)}, чтобы в журнале был виден этот тип подкласса.</li>
     * </ul>
     */
    public DataSourceProbeConfig() {
        // Пользовательский класс BeanSteps методом commit() создаёт объект BeanStepEvent и печатает строку [lifecycle].
        // Без этого вызова шаг 4 конфигурации не попадёт в журнал: урок 2 сверяет тип CGLIB-подкласса.
        BeanSteps.commit("dataSourceProbeConfig", getClass(), "constructor",
                "type=" + getClass().getName());
    }

    /**
     * Создаёт bean, которому нужен {@code DataSource}.
     *
     * <ul>
     *     <li>параметр {@code dataSource} IoC-контейнер берёт из автоконфигурации Spring Boot;</li>
     *     <li>так в производственном коде передают внешний объект в новый bean: аргумент метода {@code @Bean}, не поле {@code @Configuration}.</li>
     * </ul>
     *
     * @param dataSource пул Hikari, который собрал Spring Boot
     * @return bean {@link DataSourceProbe}
     */
    @Bean
    DataSourceProbe dataSourceProbe(DataSource dataSource) {
        return new DataSourceProbe(dataSource);
    }
}
