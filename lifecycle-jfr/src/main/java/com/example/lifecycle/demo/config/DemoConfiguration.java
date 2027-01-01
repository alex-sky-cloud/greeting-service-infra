package com.example.lifecycle.demo.config;

import com.example.lifecycle.demo.properties.DemoProperties;
import com.example.lifecycle.demo.properties.StartupProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Регистрирует классы свойств, которые инкапсулируют значения из {@code application.yml}:
 * <ul>
 *     <li>{@link DemoProperties} помечен {@code @ConfigurationProperties("lifecycle.demo")}.
 *     {@link StartupProperties} помечен {@code @ConfigurationProperties("lifecycle.startup")}.
 *     Аннотация {@code @ConfigurationProperties} задаёт префикс в yaml. Bean из класса она не создаёт;</li>
 *     <li>значения лежат в файле {@code src/main/resources/application.yml}:
 *     блок {@code lifecycle.demo} задаёт число клиентов и повторы HTTP,
 *     блок {@code lifecycle.startup} задаёт ключи отчётов и имена bean для advisors;</li>
 *     <li>{@code @EnableConfigurationProperties} стоит на этом классе {@code DemoConfiguration}.
 *     Spring Boot читает её, когда IoC-контейнер загружает {@code DemoConfiguration} как {@code @Configuration};</li>
 *     <li>после этого Spring Boot создаёт bean {@link DemoProperties} и bean {@link StartupProperties}.
 *     Конструктор этих объектов уже отработал, в полях пока значения по умолчанию из класса, yaml ещё не скопирован;</li>
 *     <li>значения из блоков yaml копирует в поля обработчик {@code ConfigurationPropertiesBindingPostProcessor}.
 *     Это происходит в фазе 3 «Инициализация и proxy»: Java-объект bean уже создан, методы инициализации ещё не вызваны, proxy ещё нет.
 *     Конкретно это шаг 7 «{@code BeanPostProcessor.postProcessBeforeInitialization}» —
 *     обработка созданного bean до методов инициализации.
 *     IoC-контейнер вызывает {@code ConfigurationPropertiesBindingPostProcessor.postProcessBeforeInitialization()}
 *     и передаёт уже созданный bean свойств. Обработчик копирует значения из yaml в поля;</li>
 *     <li>{@code @EnableConfigurationProperties} вешают именно на {@code @Configuration},
 *     потому что IoC-контейнер разбирает такие аннотации только у конфигурационных классов,
 *     которые нашёл при сканировании. На обычном классе без {@code @Configuration} Spring эту аннотацию не увидит
 *     и bean свойств не создаст;</li>
 *     <li>класс {@code DemoConfiguration} лежит в пакете {@code demo.config}, поэтому сканирование его находит;</li>
 *     <li>когда bean свойств уже есть, IoC-контейнер передаёт {@link DemoProperties} и {@link StartupProperties}
 *     в конструктор {@link com.example.lifecycle.demo.ConcurrentAccountRequests};</li>
 *     <li>если {@code @EnableConfigurationProperties} убрать, bean {@link DemoProperties} и {@link StartupProperties}
 *     не появятся. Конструктор {@code ConcurrentAccountRequests} не получит эти зависимости, приложение не стартует.</li>
 * </ul>
 */
@Configuration
@EnableConfigurationProperties({
        DemoProperties.class,
        StartupProperties.class
})
public class DemoConfiguration {
}
