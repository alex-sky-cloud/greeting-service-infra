package ru.interview.loom.lessons.lesson05.examples;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Помощник примеров урока 5. Достаёт исходник программы {@code PinProbe} из ресурсов тестов во временную папку.
 */
final class PinProbeSource {

    private static final String RESOURCE = "/ru/interview/loom/lessons/lesson05/examples/PinProbe.java";

    private PinProbeSource() {
    }

    /**
     * Копирует исходник пробы во временную папку.
     *
     * @return путь к скопированному файлу {@code PinProbe.java}
     * @throws IOException если файл не удалось скопировать
     */
    static Path extract() throws IOException {
        Path source = Files.createTempDirectory("pin-probe").resolve("PinProbe.java");
        try (InputStream resource = PinProbeSource.class.getResourceAsStream(RESOURCE)) {
            Files.copy(resource, source, StandardCopyOption.REPLACE_EXISTING);
        }
        return source;
    }
}
