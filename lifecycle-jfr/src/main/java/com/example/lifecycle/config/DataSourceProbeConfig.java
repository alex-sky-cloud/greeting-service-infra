package com.example.lifecycle.config;

import com.example.lifecycle.jfr.bean.BeanStepEvent;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Этот класс предназначен для того, чтобы показать CGLIB-подкласс {@code @Configuration}
 * и передать {@code DataSource} в новый bean методом {@code @Bean}.
 *
 * <ul>
 *     <li>в производственном коде у класса {@code @Configuration} свой конструктор не пишут.
 *     IoC-контейнер вызывает конструктор по умолчанию.
 *     Внешние объекты вроде {@code DataSource} передают параметрами методов {@code @Bean}, не полями и не аргументами конструктора конфигурации;</li>
 *     <li>явный конструктор здесь нужен только шагу 2.
 *     На шаге 2 {@code ConfigurationClassPostProcessor} записывает в {@code BeanDefinition}
 *     класс {@code DataSourceProbeConfig$$SpringCGLIB$$0}.
 *     Конструктор вызывается уже на шаге 4 у этого подкласса.
 *     Без {@link BeanSteps#commit(String, Class, String, String)} имя подкласса не попадёт
 *     в строку {@code [lifecycle]}, в объект {@code BeanStepEvent} и в файл {@code .jfr};</li>
 *     <li>{@code DataSource} создаёт {@code DataSourceAutoConfiguration} по {@code spring.datasource} в {@code application.yml}.
 *     Метод {@code DataSourceProbeConfig.dataSourceProbe()} получает этот {@code DataSource} параметром
 *     и создаёт bean {@link DataSourceProbe}.
 *     Так внешний объект передают в производственном коде.</li>
 * </ul>
 */
@Configuration
public class DataSourceProbeConfig {

    /**
     * В производственном коде у {@code @Configuration} такой конструктор не пишут.
     * Здесь он нужен только шагу 2: {@code ConfigurationClassPostProcessor} уже подменил класс
     * на {@code DataSourceProbeConfig$$SpringCGLIB$$0}, и конструктор должен это показать.
     *
     * <ul>
     *     <li>{@code DataSource} в конструктор не передают;</li>
     *     <li>метод {@link BeanSteps#commit(String, Class, String, String)} печатает сообщение
     *     с именем шага и фактическим классом CGLIB-подкласса,
     *     например {@code [lifecycle] constructor  bean=dataSourceProbeConfig}.</li>
     * </ul>
     */
    public DataSourceProbeConfig() {
        // Пользовательский класс BeanSteps методом commit() создаёт объект BeanStepEvent
        // и печатает сообщение с именем шага и фактическим классом CGLIB-подкласса.
        // Без этого вызова имя CGLIB-подкласса не попадёт в консоль и в файл .jfr.
        // Урок шага 2 это имя сверяет.
        BeanSteps.commit(
                "dataSourceProbeConfig",
                getClass(),
                "constructor",
                "type=" + getClass().getName()
        );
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
