package ru.interview.loom.lessons.lesson02;

import static org.assertj.core.api.Assertions.assertThat;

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
}
