package ru.interview.loom.lessons.lesson07.examples;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 7. Показывают Future и параллельные вызовы.
 */
class Lesson07ExamplesTest {

    /**
     * Показывает submit() и get().
     * В консоли смотрите: get() ждёт результат и возвращает курс.
     */
    @Test
    void submitReturnsFutureAndGetWaitsForResult() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // Отправляем задачу, которая спит 100 мс и возвращает курс
            Future<String> rate = executor.submit(() -> {
                Thread.sleep(Duration.ofMillis(100));

                return "курс";
            });

            System.out.println("Задача отправлена, isDone() = " + rate.isDone());

            // Ждём результат
            System.out.println("get() вернул: " + rate.get());
        }
    }

    /**
     * Показывает три параллельных вызова по 300 мс.
     * В консоли смотрите общее время: около 300 мс, а не 900 мс.
     */
    @Test
    void parallelCallsTakeAsLongAsTheSlowestOne() throws Exception {
        // Запоминаем время старта
        long startedAt = System.nanoTime();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // Отправляем три задачи, каждая спит 300 мс
            Future<String> rate = executor.submit(() -> {
                Thread.sleep(Duration.ofMillis(300));

                return "курс";
            });

            Future<String> quote = executor.submit(() -> {
                Thread.sleep(Duration.ofMillis(300));

                return "котировка";
            });

            Future<String> news = executor.submit(() -> {
                Thread.sleep(Duration.ofMillis(300));

                return "новости";
            });

            // Ждём результаты по очереди и печатаем
            System.out.println("Результаты: " + rate.get() + ", " + quote.get() + ", " + news.get());
        }

        // Считаем время
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        System.out.println("Общее время, мс: " + elapsed.toMillis() + " (последовательно было бы около 900)");
    }

    /**
     * Показывает, что ошибка задачи приходит из get() как ExecutionException.
     * В консоли смотрите тип исключения, его причину и сообщение причины.
     */
    @Test
    void failureOfCallIsWrappedIntoExecutionException() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // Отправляем задачу, которая падает через 10 мс
            Future<String> broken = executor.submit(() -> {
                Thread.sleep(Duration.ofMillis(10));

                throw new IllegalStateException("биржа недоступна");
            });

            // Вызываем get() и печатаем, что пришло
            try {
                broken.get();
            } catch (ExecutionException exception) {
                System.out.println("get() бросил: " + exception.getClass().getSimpleName());
                System.out.println("Причина: " + exception.getCause().getClass().getSimpleName());
                System.out.println("Сообщение причины: " + exception.getCause().getMessage());
            }
        }
    }
}
