package com.example.lifecycle;

import com.example.lifecycle.jfr.LifecycleRecording;
import jdk.jfr.Recording;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.metrics.jfr.FlightRecorderApplicationStartup;

import java.nio.file.Path;

/**
 * Демонстрация жизненного цикла бина через JFR.
 *
 * <ul>
 *     <li>до {@code run} включается запись JFR с узким набором событий;</li>
 *     <li>{@link FlightRecorderApplicationStartup} пишет шаги контейнера:
 *      <ul>{@code refresh},</ul>
 *      <ul>разбор {@code @Configuration},</ul>
 *      <ul>{@code spring.beans.instantiate};</ul>
 *     </li>
 *     <li>обычный стек Spring MVC + JDBC + Flyway + PostgreSQL, без WebFlux;</li>
 *     <li>виртуальные потоки включены свойством {@code spring.threads.virtual.enabled}.</li>
 * </ul>
 */
@SpringBootApplication
public class LifecycleJfrApplication {

    /**
     * Стартует JFR, подключает {@code FlightRecorderApplicationStartup} и поднимает контекст.
     *
     * @param args аргументы командной строки
     * @throws Exception если запись JFR не открылась
     */
    public static void main(String[] args) throws Exception {
        // IntelliJ читает консоль как UTF-8; без этого JVM на Windows пишет системной страницей.
        ConsoleUtf8.install();

        //путь к файлу, в который пишется stackTrace
        Path recordingFile = Path.of(System.getProperty("lifecycle.jfr", "build/lifecycle.jfr"));

        // Запись должна начаться до refresh контекста, иначе шаги instantiate не попадут в файл.
        Recording recording = LifecycleRecording.start(recordingFile);

        SpringApplication application = new SpringApplication(LifecycleJfrApplication.class);
        application.setApplicationStartup(new FlightRecorderApplicationStartup());
        application.addInitializers(context ->
                context.getBeanFactory().registerSingleton("jfrRecording", recording));
        application.run(args);
    }
}
