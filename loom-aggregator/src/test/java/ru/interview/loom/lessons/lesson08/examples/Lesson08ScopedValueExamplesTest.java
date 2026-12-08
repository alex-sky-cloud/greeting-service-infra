package ru.interview.loom.lessons.lesson08.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Subtask;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 8. Тест показывает, что подзадачи StructuredTaskScope наследуют ScopedValue.
 */
class Lesson08ScopedValueExamplesTest {

    private static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();

    @Test
    void forkedSubtasksInheritScopedValue() throws Exception {
        String seenInSubtask = ScopedValue.where(REQUEST_ID, "req-42").call(() -> {
            try (var scope = StructuredTaskScope.open()) {
                Subtask<String> subtask = scope.fork(REQUEST_ID::get);
                scope.join();
                return subtask.get();
            }
        });

        // В уроке 6 обычный дочерний поток привязку не увидел. Подзадача scope её наследует.
        assertThat(seenInSubtask).isEqualTo("req-42");
    }
}
