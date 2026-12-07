package ru.interview.loom.lessons.lesson02;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 2. Пока класс {@link VirtualThreadCreation} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson02ExerciseTest {

    private final VirtualThreadCreation creation = new VirtualThreadCreation();

    @Test
    void startNamedReturnsStartedVirtualThreadWithName() throws InterruptedException {
        AtomicBoolean executed = new AtomicBoolean();

        Thread thread = creation.startNamed("report-worker", () -> executed.set(true));
        thread.join();

        assertThat(thread.isVirtual()).isTrue();
        assertThat(thread.getName()).isEqualTo("report-worker");
        assertThat(executed).isTrue();
    }

    @Test
    void shortcutReturnsStartedVirtualThread() throws InterruptedException {
        AtomicBoolean executed = new AtomicBoolean();

        Thread thread = creation.startWithShortcut(() -> executed.set(true));
        thread.join();

        assertThat(thread.isVirtual()).isTrue();
        assertThat(executed).isTrue();
    }

    @Test
    void factoryCreatesNumberedVirtualThreadsWithoutStartingThem() {
        ThreadFactory factory = creation.numberedFactory("worker-");

        Thread first = factory.newThread(() -> { });
        Thread second = factory.newThread(() -> { });

        assertThat(first.isVirtual()).isTrue();
        assertThat(first.getName()).isEqualTo("worker-0");
        assertThat(second.getName()).isEqualTo("worker-1");
        assertThat(first.getState()).isEqualTo(Thread.State.NEW);
    }

    @Test
    void everyExecutorTaskSeesVirtualThread() throws ExecutionException, InterruptedException {
        List<Boolean> seen = creation.runInExecutor(5);

        assertThat(seen).containsExactly(true, true, true, true, true);
    }

    @Test
    void executorWithoutTasksGivesEmptyList() throws ExecutionException, InterruptedException {
        assertThat(creation.runInExecutor(0)).isEmpty();
    }
}
