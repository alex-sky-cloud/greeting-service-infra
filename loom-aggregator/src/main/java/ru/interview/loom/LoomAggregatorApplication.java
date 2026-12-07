package ru.interview.loom;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Точка входа приложения-агрегатора.
 *
 * <p>Приложение отвечает клиенту отчётом, собранным из нескольких внешних сервисов:
 * курс валют, котировка с биржи и новости из нескольких источников. Внешние сервисы
 * эмулируются HTTP-заглушками в этом же приложении ({@code /stub/**}), поэтому агрегатор
 * действительно ходит по сети через {@code RestClient}.</p>
 *
 * <ul>
 *   <li><b>Виртуальные потоки</b> включены свойством {@code spring.threads.virtual.enabled=true}:
 *   Tomcat обрабатывает каждый запрос в отдельном виртуальном потоке.</li>
 *   <li><b>Structured concurrency</b> ({@code StructuredTaskScope}, preview в Java 27)
 *   управляет группой подзадач внутри одного запроса.</li>
 * </ul>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class LoomAggregatorApplication {

    /**
     * Создаёт конфигурационный класс; Spring вызывает конструктор сам.
     */
    public LoomAggregatorApplication() {
    }

    /**
     * Запускает Spring Boot.
     *
     * <p>Запускать с флагом {@code --enable-preview}: задачи {@code bootRun} и {@code test}
     * добавляют его сами (см. {@code build.gradle}).</p>
     *
     * @param args аргументы командной строки
     */
    public static void main(String[] args) {
        SpringApplication.run(LoomAggregatorApplication.class, args);
    }
}
