package com.example.vtcourse.common;

import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Записывает JFR-события {@code jdk.VirtualThreadPinned}, пока выполняется действие.
 * Каждое событие — случай, когда виртуальный поток заблокировался, не освободив поток-носитель.
 */
public final class PinnedEvents {

    private static final String PINNED_EVENT = "jdk.VirtualThreadPinned";

    private PinnedEvents() {
    }

    /**
     * Запись последнего прогона. Её можно открыть командой {@code jfr print}
     * или плагином Java JFR Profiler. Путь: {@code virtual-threads-study/build/pinned-events.jfr}.
     */
    public static final Path DUMP = moduleDump();

    /** Выполняет действие и возвращает события закрепления, записанные за это время. */
    public static List<RecordedEvent> during(ThrowingAction action) throws Exception {
        Files.createDirectories(DUMP.getParent());
        deletePreviousDumps();
        try (Recording recording = new Recording(Configuration.getConfiguration("default"))) {
            recording.enable(PINNED_EVENT).withThreshold(Duration.ZERO).withStackTrace();
            recording.enable("jdk.VirtualThreadStart");
            recording.enable("jdk.VirtualThreadEnd");
            recording.start();
            action.run();
            recording.stop();
            recording.dump(DUMP);
        }
        copyBesideWorkingDirectory();
        return pinnedOnly(RecordingFile.readAllEvents(DUMP));
    }

    /** Удаляет прошлый {@code pinned-events.jfr} и его копии, без диалога. */
    private static void deletePreviousDumps() {
        for (Path dump : dumpCopies()) {
            deleteIfPresent(dump);
        }
    }

    private static void deleteIfPresent(Path dump) {
        try {
            Files.deleteIfExists(dump);
        } catch (java.io.IOException ignored) {
            // вкладка IDEA держит файл; dump ниже перезапишет путь, если он свободен
        }
    }

    private static List<RecordedEvent> pinnedOnly(List<RecordedEvent> events) {
        List<RecordedEvent> pinned = new ArrayList<>();
        for (RecordedEvent event : events) {
            if (PINNED_EVENT.equals(event.getEventType().getName())) {
                pinned.add(event);
            }
        }
        return pinned;
    }

    private static void copyBesideWorkingDirectory() throws Exception {
        Path dump = DUMP.toAbsolutePath().normalize();
        for (Path copy : dumpCopies()) {
            if (copy.equals(dump)) {
                continue;
            }
            Files.createDirectories(copy.getParent());
            copyIfFree(dump, copy);
        }
    }

    private static List<Path> dumpCopies() {
        Path dump = DUMP.toAbsolutePath().normalize();
        Path local = Path.of("pinned-events.jfr").toAbsolutePath().normalize();
        Path ideaTab = dump.getParent().getParent()
                .resolve("src/main/java/com/example/vtcourse/t03/payments/service/pinned-events.jfr");
        List<Path> copies = new ArrayList<>();
        copies.add(dump);
        copies.add(local);
        copies.add(ideaTab);
        return copies;
    }

    private static void copyIfFree(Path dump, Path target) throws Exception {
        if (target.equals(dump)) {
            return;
        }
        try {
            Files.copy(dump, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.FileSystemException ignored) {
            // вкладка IDEA держит файл; запись уже лежит в build/pinned-events.jfr
        }
    }

    private static Path moduleDump() {
        Path directory = Path.of("").toAbsolutePath().normalize();
        while (directory != null) {
            if (Files.exists(directory.resolve("settings.gradle"))) {
                return directory.resolve("build").resolve("pinned-events.jfr");
            }
            directory = directory.getParent();
        }
        return Path.of("build", "pinned-events.jfr");
    }
}
