package ru.interview.loom.lessons.lesson02;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 2. Пока класс {@link ExecutorVirtualThreadRunner} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson02ExecutorExerciseTest {

    private final ExecutorVirtualThreadRunner runner = new ExecutorVirtualThreadRunner();

    @Test
    void everyExecutorTaskSeesVirtualThread() throws ExecutionException, InterruptedException {
        List<Boolean> seen = runner.runInExecutor(5);

        assertThat(seen).containsExactly(true, true, true, true, true);
    }

    @Test
    void executorWithoutTasksGivesEmptyList() throws ExecutionException, InterruptedException {
        assertThat(runner.runInExecutor(0)).isEmpty();
    }
}
