package com.example.vtcourse.common;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * Записывает JFR-события {@code jdk.VirtualThreadPinned}, пока выполняется действие.
 * Каждое событие — случай, когда виртуальный поток заблокировался, не освободив поток-носитель.
 */
public final class PinnedEvents {

    private static final String PINNED_EVENT = "jdk.VirtualThreadPinned";

    private PinnedEvents() {
    }

    /** Выполняет действие и возвращает все события закрепления, записанные за это время. */
    public static List<RecordedEvent> during(ThrowingAction action) throws Exception {
        Path file = Files.createTempFile("pinned", ".jfr");
        try {
            try (Recording recording = new Recording()) {
                recording.enable(PINNED_EVENT).withThreshold(Duration.ZERO).withStackTrace();
                recording.start();
                action.run();
                recording.stop();
                recording.dump(file);
            }
            return RecordingFile.readAllEvents(file);
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
