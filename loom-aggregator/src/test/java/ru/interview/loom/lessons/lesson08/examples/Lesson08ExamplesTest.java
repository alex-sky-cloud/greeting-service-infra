package ru.interview.loom.lessons.lesson08.examples;

import java.time.Duration;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 8. StructuredTaskScope в Java 27 это preview API, флаг --enable-preview уже есть в build.gradle.
 */
class Lesson08ExamplesTest {

    /**
     * Показывает fork(), join() и get().
     * В консоли смотрите: результаты доступны только после join().
     */
    @Test
    void forkJoinAndGetCollectResults() throws Exception {
        try (var scope = StructuredTaskScope.open()) {
            // Запускаем две подзадачи по 100 мс
            Subtask<String> rate = scope.fork(() -> {
                Thread.sleep(Duration.ofMillis(100));

                return "курс";
            });

            Subtask<String> quote = scope.fork(() -> {
                Thread.sleep(Duration.ofMillis(100));

                return "котировка";
            });

            // Ждём обе подзадачи
            scope.join();

            // Печатаем результаты
            System.out.println("rate: " + rate.get());
            System.out.println("quote: " + quote.get());
        }
    }

    /**
     * Показывает, что каждая подзадача работает в новом virtual thread.
     * В консоли смотрите isVirtual() внутри подзадачи: true.
     */
    @Test
    void everyForkRunsInNewVirtualThread() throws Exception {
        try (var scope = StructuredTaskScope.open()) {
            // Запускаем подзадачу, которая проверяет свой поток
            Subtask<Boolean> isVirtual = scope.fork(() -> Thread.currentThread().isVirtual());

            // Ждём подзадачу
            scope.join();

            // Печатаем результат
            System.out.println("isVirtual() внутри подзадачи: " + isVirtual.get());
        }
    }

    /**
     * Показывает, что get() до join() запрещён.
     * В консоли смотрите: get() до join() бросает IllegalStateException, после join() работает.
     */
    @Test
    void getBeforeJoinIsForbidden() throws Exception {
        try (var scope = StructuredTaskScope.open()) {
            // Запускаем подзадачу на 100 мс
            Subtask<String> rate = scope.fork(() -> {
                Thread.sleep(Duration.ofMillis(100));

                return "курс";
            });

            // Пробуем get() до join()
            try {
                rate.get();
            } catch (IllegalStateException exception) {
                System.out.println("get() до join() бросил " + exception.getClass().getSimpleName());
            }

            // Ждём подзадачу и читаем результат
            scope.join();

            System.out.println("get() после join(): " + rate.get());
        }
    }
}
