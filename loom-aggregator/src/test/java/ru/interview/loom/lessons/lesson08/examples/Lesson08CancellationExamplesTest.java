package ru.interview.loom.lessons.lesson08.examples;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.CancelledByTimeoutException;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 8. Показывают, как StructuredTaskScope отменяет подзадачи при ошибке и по таймауту.
 */
class Lesson08CancellationExamplesTest {

    /**
     * Показывает, что первая ошибка отменяет остальные подзадачи, а join() бросает исключение.
     * В консоли смотрите: медленная подзадача получила прерывание, общее время намного меньше 10 секунд.
     */
    @Test
    void firstFailureCancelsSiblingsAndJoinThrows() throws Exception {
        // Запоминаем время старта
        long startedAt = System.nanoTime();

        try (var scope = StructuredTaskScope.open()) {
            // Запускаем медленную подзадачу на 10 секунд
            scope.fork(() -> {
                try {
                    Thread.sleep(Duration.ofSeconds(10));
                } catch (InterruptedException interrupted) {
                    System.out.println("Подзадача новости: сон прерван");

                    throw interrupted;
                }

                return "новости";
            });

            // Запускаем подзадачу, которая падает через 100 мс
            scope.fork(() -> {
                Thread.sleep(Duration.ofMillis(100));

                throw new IOException("биржа недоступна");
            });

            // Ждём результат: join() бросает исключение из первой ошибки
            try {
                scope.join();
            } catch (ExecutionException exception) {
                System.out.println("join() бросил: " + exception.getClass().getSimpleName());
                System.out.println("Причина: " + exception.getCause().getClass().getSimpleName()
                        + ", сообщение: " + exception.getCause().getMessage());
            }
        }

        // Считаем время
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        System.out.println("Общее время, мс: " + elapsed.toMillis());
    }

    /**
     * Показывает отмену всего scope по таймауту 300 мс.
     * В консоли смотрите: join() бросил исключение с причиной CancelledByTimeoutException, подзадача прервана.
     */
    @Test
    void timeoutCancelsWholeScope() throws Exception {
        try (var scope = StructuredTaskScope.open(configuration -> configuration.withTimeout(Duration.ofMillis(300)))) {
            // Запускаем медленную подзадачу на 10 секунд
            scope.fork(() -> {
                try {
                    Thread.sleep(Duration.ofSeconds(10));
                } catch (InterruptedException interrupted) {
                    System.out.println("Подзадача: сон прерван по таймауту");

                    throw interrupted;
                }

                return "медленно";
            });

            // Ждём результат: по таймауту join() бросает исключение
            try {
                scope.join();
            } catch (ExecutionException exception) {
                boolean byTimeout = exception.getCause() instanceof CancelledByTimeoutException;

                System.out.println("join() бросил: " + exception.getClass().getSimpleName());
                System.out.println("Причина CancelledByTimeoutException: " + byTimeout);
            }
        }
    }
}
