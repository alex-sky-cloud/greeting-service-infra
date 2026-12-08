package ru.interview.loom.lessons.lesson03;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 3. Пока класс {@link IndexedBlockingTasks} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson03IndexedExerciseTest {

    private final IndexedBlockingTasks tasks = new IndexedBlockingTasks();

    @Test
    void sumOfIndexesIsCountedFromZero() throws ExecutionException, InterruptedException {
        // 0 + 1 + ... + 99
        assertThat(tasks.sumOfIndexes(100, Duration.ofMillis(10))).isEqualTo(4_950L);
    }
}
