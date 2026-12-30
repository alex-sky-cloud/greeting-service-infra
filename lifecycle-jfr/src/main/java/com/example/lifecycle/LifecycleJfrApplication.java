package com.example.lifecycle;

import com.example.lifecycle.jfr.LifecycleRecording;
import jdk.jfr.Recording;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.metrics.jfr.FlightRecorderApplicationStartup;

import java.nio.file.Path;

/**
 * Демонстрация жизненного цикла bean через JFR.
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
        // IntelliJ ждёт UTF-8, а JVM на Windows пишет системной страницей.
        // ConsoleUtf8.install переключает System.out на UTF-8.
        ConsoleUtf8.install();

        // По умолчанию файл лежит в build/lifecycle.jfr.
        // Свойство lifecycle.jfr задаёт другой путь, если его передали при запуске.
        Path recordingFile = Path.of(System.getProperty("lifecycle.jfr", "build/lifecycle.jfr"));

        // Если запись открыть после refresh, шаги instantiate уже прошли мимо файла.
        // Поэтому start вызывают до SpringApplication.run.
        Recording recording = LifecycleRecording.start(recordingFile);

        SpringApplication application = getSpringApplication(recording);
        application.run(args);
    }

    private static SpringApplication getSpringApplication(Recording recording) {
        SpringApplication application = new SpringApplication(LifecycleJfrApplication.class);

        // По умолчанию ApplicationStartup ничего не пишет в JFR.
        // FlightRecorderApplicationStartup кладёт шаги контейнера в FlightRecorderStartupEvent.
        application.setApplicationStartup(new FlightRecorderApplicationStartup());

        // ConcurrentAccountRequests должен выгрузить ту же запись, которую открыли здесь.
        // Поэтому recording кладут в фабрику как singleton jfrRecording.
        application.addInitializers(context ->
                context.getBeanFactory().registerSingleton("jfrRecording", recording));
        return application;
    }
}
