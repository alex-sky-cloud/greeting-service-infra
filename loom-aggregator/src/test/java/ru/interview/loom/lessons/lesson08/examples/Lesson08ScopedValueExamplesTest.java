package ru.interview.loom.lessons.lesson08.examples;

import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 8. Показывают, что подзадачи StructuredTaskScope наследуют ScopedValue.
 */
class Lesson08ScopedValueExamplesTest {

    private static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();

    /**
     * Показывает, что подзадача scope видит ScopedValue из потока, который открыл scope.
     * В консоли смотрите: подзадача увидела req-42. В уроке 6 обычный дочерний поток привязку не видел.
     */
    @Test
    void forkedSubtasksInheritScopedValue() throws Exception {
        // Привязываем REQUEST_ID, открываем scope и читаем значение в подзадаче
        String seenInSubtask = ScopedValue.where(REQUEST_ID, "req-42").call(() -> {
            try (var scope = StructuredTaskScope.open()) {
                // Запускаем подзадачу, которая читает привязку
                Subtask<String> subtask = scope.fork(REQUEST_ID::get);

                // Ждём подзадачу
                scope.join();

                return subtask.get();
            }
        });

        // Печатаем результат
        System.out.println("Подзадача увидела REQUEST_ID: " + seenInSubtask);
    }
}
