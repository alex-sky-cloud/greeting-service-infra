package com.example.lifecycle.jfr;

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

        // FlightRecorderStartupEvent пишет только шаги ApplicationStartup самого Spring.
        // Прикладные callback bean туда не входят.
        // enable включает этот тип события по полному имени класса, не по пакету yaml.
        // withStackTrace кладёт стек вызовов, чтобы видеть метод, который начал шаг.
        recording.enable("org.springframework.core.metrics.jfr.FlightRecorderStartupEvent")
                .withStackTrace();

        // Конструктор, populateBean, @PostConstruct и границы transaction Spring в FlightRecorderStartupEvent не пишет.
        // enable включает наши события BeanStep и TransactionStep, чтобы эти callback попали в файл.
        recording.enable("com.example.lifecycle.jfr.BeanStep").withStackTrace();
        recording.enable("com.example.lifecycle.jfr.TransactionStep").withStackTrace();

        // Клиенты ConcurrentAccountRequests работают в виртуальных потоках user-N.
        // enable включает jdk.VirtualThreadStart, чтобы старт этих потоков был виден в JFR.
        recording.enable("jdk.VirtualThreadStart");

        // Pinning приклеивает виртуальный поток к carrier и его нужно видеть в разборе.
        // enable включает jdk.VirtualThreadPinned.
        // withThreshold оставляет только pinning дольше 1 мс.
        // withStackTrace показывает вызов, на котором поток прикрепился к carrier.
        recording.enable("jdk.VirtualThreadPinned")
                .withThreshold(Duration.ofMillis(1))
                .withStackTrace();

        // JDBC ждёт ответ PostgreSQL на TCP-сокете.
        // enable включает jdk.SocketRead.
        // withThreshold оставляет чтения дольше 1 мс.
        recording.enable("jdk.SocketRead")
                .withThreshold(Duration.ofMillis(1));

        recording.start();
        return recording;
    }
}
