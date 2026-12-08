package ru.interview.loom.lessons.lesson03;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 3. Пока класс {@link DistinctThreadCounter} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson03DistinctThreadsExerciseTest {

    private final DistinctThreadCounter counter = new DistinctThreadCounter();

    @Test
    void everyTaskRunsInItsOwnThread() throws InterruptedException {
        assertThat(counter.countDistinctThreads(1_000, Duration.ofMillis(50))).isEqualTo(1_000);
    }
}
