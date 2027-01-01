package com.example.lifecycle;

import com.example.lifecycle.jfr.recording.LifecycleRecording;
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
        /*Если при старте ничего не указали, файл будет build/lifecycle.jfr.
        Если при старте передали -Dlifecycle.jfr=D:\tmp\demo.jfr,  файл будет находится в D:\tmp\demo.jfr.*/
        Path recordingFile = Path.of(System.getProperty("lifecycle.jfr", "build/lifecycle.jfr"));

        // Если запись открыть после refresh(), шаги жизненного цикла bean -> instantiate уже не попадут в нашу запись.
        // Поэтому запись событий, вызывают до SpringApplication.run.
        Recording recording = LifecycleRecording.start(recordingFile);

        SpringApplication application = getSpringApplication(recording);

        // run поднимает ApplicationContext и внутри вызывает refresh.
        // Шаги ApplicationStartup пишутся в JFR именно во время этого вызова.
        // ApplicationStartup — интерфейс Spring. Он отмечает шаги запуска ApplicationContex
        application.run(args);
    }

    private static SpringApplication getSpringApplication(Recording recording) {

        // Контекст ещё не создан, шаги контейнера ещё не пишутся.
        // new SpringApplication только готовит для запуска класс, который является точкой входа в приложение.
        SpringApplication application = new SpringApplication(LifecycleJfrApplication.class);

        // По умолчанию ApplicationStartup ничего не пишет в JFR.
        // FlightRecorderApplicationStartup кладёт шаги контейнера в FlightRecorderStartupEvent.
        //FlightRecorderStartupEvent — класс, который хранит одно событие запуска в конкретный момент времени. Событие инициирует Spring. Этот объект потом читает Java Flight Recorder.
        application.setApplicationStartup(new FlightRecorderApplicationStartup());

        // addInitializers с registerSingleton кладёт объект recording в контейнер.
        // Поэтому recording кладут в BeanFactory, как singleton jfrRecording.
        // До старта контекста наш пользовательский класс LifecycleRecording открывает объект Recording. События JFR пишутся в него.
        // Потом ConcurrentAccountRequests берёт объект Recording оттуда как источник и делает dump событий (которые к этому моменту накопились в этом объекте Recording) в файл.
        application.addInitializers(
                context ->
                context.getBeanFactory()
                        .registerSingleton( //регистрируем объект класса Recording, как singleton
                                "jfrRecording",
                                recording
                        )
        );

        return application;
    }
}
