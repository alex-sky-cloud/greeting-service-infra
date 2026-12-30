package com.example.lifecycle.jfr;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import jdk.jfr.Recording;

/**
 * Включает JFR с узким набором событий.
 *
 * <ul>
 *     <li>шаги запуска Spring {@code FlightRecorderStartupEvent};</li>
 *     <li>свои {@link BeanStepEvent} и {@link TransactionStepEvent};</li>
 *     <li>старт виртуального потока и {@code jdk.VirtualThreadPinned};</li>
 *     <li>чтение сокета, чтобы видеть ожидание PostgreSQL.</li>
 * </ul>
 *
 * <p>Остальные события JVM не включаются: в записи остаются только шаги жизненного цикла и запрос.</p>
 */
public final class LifecycleRecording {

    private LifecycleRecording() {
    }

    /**
     * Создаёт запись, включает нужные события и стартует её до {@code SpringApplication.run}.
     *
     * <ul>
     *     <li>файл пишется в {@code destination};</li>
     *     <li>при остановке JVM запись дописывается сама ({@code dumpOnExit}).</li>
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

        // Шаги ApplicationStartup: instantiate DataSource, Flyway, accountServiceImpl.
        recording.enable("org.springframework.core.metrics.jfr.FlightRecorderStartupEvent")
                .withStackTrace();

        // Колбэки бина, которые Spring в StartupStep не выделяет.
        recording.enable("com.example.lifecycle.jfr.BeanStep").withStackTrace();
        recording.enable("com.example.lifecycle.jfr.TransactionStep").withStackTrace();

        // Три клиента из ConcurrentAccountRequests идут виртуальными потоками.
        recording.enable("jdk.VirtualThreadStart");
        recording.enable("jdk.VirtualThreadPinned")
                .withThreshold(Duration.ofMillis(1))
                .withStackTrace();

        // JDBC читает PostgreSQL через сокет.
        recording.enable("jdk.SocketRead")
                .withThreshold(Duration.ofMillis(1));

        recording.start();
        return recording;
    }
}
