package com.example.lifecycle.jfr.recording;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import jdk.jfr.Recording;


/**
 * Открывает запись JFR до вызова метода {@code refresh} из ApplicationContext.
 *
 * <p>{@code new Recording()} создаёт запись без настроек. Типы событий выключены.
 * Метод {@link #start} включает только те типы, по которым разбирают жизненный цикл.</p>
 */
public final class LifecycleRecording {

    private LifecycleRecording() {
    }

    /**
     * Создаёт запись и включает типы событий до метода {@code SpringApplication.run()}.
     *
     * <ul>
     *     <li>запись нужно открыть до метода {@code ApplicationContext.refresh()},
     *     иначе шаг {@code spring.beans.instantiate} не попадёт в файл;</li>
     *     <li>файл пишется в параметр {@code destination};</li>
     *     <li>если приложение остановить до сохранения файла,
     *     метод {@code Recording.setDumpOnExit()} всё равно запишет файл на диск.</li>
     * </ul>
     *
     * @param destination путь к {@code .jfr}
     * @return открытая запись
     * @throws IOException если каталог файла нельзя создать
     */
    public static Recording start(Path destination) throws IOException {

        Path parent = destination.getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        Recording recording = new Recording();
        recording.setName("bean-lifecycle");
        recording.setDestination(destination);
        recording.setDumpOnExit(true);


        // Метод Recording.enable() включает запись объектов класса FlightRecorderStartupEvent.
        // Без этого вызова такие объекты в файл не попадут.
        // Метод withStackTrace() включает трассировку стека для этого события.
        // Трассировка стека — список методов, которые выполнялись, когда объект события создали.
        recording.enable("org.springframework.core.metrics.jfr.FlightRecorderStartupEvent")
                .withStackTrace();

        // Метод enable() включает типы пользовательских классов BeanStepEvent и TransactionStepEvent, чтобы callbacks методы из этих классов попали в файл JFR.
        recording.enable("com.example.lifecycle.jfr.BeanStep").withStackTrace();
        recording.enable("com.example.lifecycle.jfr.TransactionStep").withStackTrace();

        // Клиенты ConcurrentAccountRequests работают в виртуальных потоках user-N.
        // enable включает jdk.VirtualThreadStart, чтобы старт этих потоков был виден в JFR.
        recording.enable("jdk.VirtualThreadStart");

        // Клиенты ConcurrentAccountRequests работают в виртуальных потоках user-N.
        // Если такой поток ждёт и не может отцепиться от carrier, JVM создаёт событие pinning.
        // Метод Recording.enable() включает запись объектов jdk.VirtualThreadPinned.
        // Без этого вызова такие объекты в файл не попадут.
        // Метод withThreshold() задаёт порог: в файл попадёт только pinning дольше 1 мс.
        // Метод withStackTrace() включает трассировку стека для этого события.
        // Трассировка стека — список методов, которые выполнялись, когда объект события создали.
        recording.enable("jdk.VirtualThreadPinned")
                .withThreshold(Duration.ofMillis(1))
                .withStackTrace();

        // Клиенты ConcurrentAccountRequests читают счёт через JDBC и платежи через JPA.
        // Поток ждёт ответ PostgreSQL на TCP-сокете. В этот момент JVM создаёт событие SocketRead.
        // Метод Recording.enable() включает запись объектов jdk.SocketRead.
        // Без этого вызова такие объекты в файл не попадут.
        // Метод withThreshold() задаёт порог: в файл попадёт только чтение дольше 1 мс.
        recording.enable("jdk.SocketRead")
                .withThreshold(Duration.ofMillis(1));

        recording.start();
        return recording;
    }
}
