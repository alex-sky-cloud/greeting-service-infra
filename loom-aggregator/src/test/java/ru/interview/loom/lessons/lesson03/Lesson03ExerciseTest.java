package ru.interview.loom.lessons.lesson03;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 3. Пока класс {@link BlockingTasks} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson03ExerciseTest {

    private final BlockingTasks tasks = new BlockingTasks();

    @Test
    void tenThousandTasksWithOneSecondSleepFitIntoEightSeconds() throws InterruptedException {
        long startedAt = System.nanoTime();

        int finished = tasks.runAll(10_000, Duration.ofSeconds(1));

        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
        assertThat(finished).isEqualTo(10_000);
        assertThat(elapsed).isLessThan(Duration.ofSeconds(8));
    }

    @Test
    void runAllWithoutTasksReturnsZero() throws InterruptedException {
        assertThat(tasks.runAll(0, Duration.ofMillis(10))).isZero();
    }

    @Test
    void sumOfIndexesIsCountedFromZero() throws ExecutionException, InterruptedException {
        // 0 + 1 + ... + 99
        assertThat(tasks.sumOfIndexes(100, Duration.ofMillis(10))).isEqualTo(4_950L);
    }

    @Test
    void everyTaskRunsInItsOwnThread() throws InterruptedException {
        assertThat(tasks.countDistinctThreads(1_000, Duration.ofMillis(50))).isEqualTo(1_000);
    }
}
