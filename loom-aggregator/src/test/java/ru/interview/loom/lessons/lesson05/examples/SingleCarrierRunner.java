package ru.interview.loom.lessons.lesson05.examples;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Помощник примеров урока 5. Запускает программу {@code PinProbe} в отдельной JVM с одним потоком-носителем.
 *
 * <p>Размер планировщика виртуальных потоков задают системные свойства при старте JVM,
 * поэтому в уже запущенных тестах их не изменить. Отдельный процесс решает эту задачу.</p>
 */
final class SingleCarrierRunner {

    private SingleCarrierRunner() {
    }

    /**
     * Запускает пробу и возвращает время, которое она сама измерила.
     *
     * @param mode {@code synchronized} или {@code lock}
     * @return общее время четырёх потоков
     * @throws IOException          если процесс не удалось запустить
     * @throws InterruptedException если ожидание процесса прервали
     */
    static Duration run(String mode) throws IOException, InterruptedException {
        Path source = PinProbeSource.extract();
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(java,
                "-Djdk.virtualThreadScheduler.parallelism=1",
                "-Djdk.virtualThreadScheduler.maxPoolSize=1",
                source.toString(), mode)
                .redirectErrorStream(true)
                .start();
        String output = new String(process.getInputStream().readAllBytes()).trim();
        if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
            throw new IllegalStateException("Проба завершилась с ошибкой: " + output);
        }
        return Duration.ofMillis(Long.parseLong(output));
    }
}
