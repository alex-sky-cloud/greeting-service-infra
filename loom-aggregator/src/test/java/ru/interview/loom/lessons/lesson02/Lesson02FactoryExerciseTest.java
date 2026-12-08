package ru.interview.loom.lessons.lesson02;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.ThreadFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 2. Пока класс {@link VirtualThreadFactories} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson02FactoryExerciseTest {

    private final VirtualThreadFactories factories = new VirtualThreadFactories();

    @Test
    void factoryCreatesNumberedVirtualThreadsWithoutStartingThem() {
        ThreadFactory factory = factories.numberedFactory("worker-");

        Thread first = factory.newThread(() -> { });
        Thread second = factory.newThread(() -> { });

        assertThat(first.isVirtual()).isTrue();
        assertThat(first.getName()).isEqualTo("worker-0");
        assertThat(second.getName()).isEqualTo("worker-1");
        assertThat(first.getState()).isEqualTo(Thread.State.NEW);
    }
}
