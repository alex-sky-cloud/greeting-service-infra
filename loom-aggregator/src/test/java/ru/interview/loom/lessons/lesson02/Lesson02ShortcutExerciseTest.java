package ru.interview.loom.lessons.lesson02;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 2. Пока класс {@link ShortcutVirtualThreadStarter} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson02ShortcutExerciseTest {

    private final ShortcutVirtualThreadStarter starter = new ShortcutVirtualThreadStarter();

    @Test
    void shortcutReturnsStartedVirtualThread() throws InterruptedException {
        AtomicBoolean executed = new AtomicBoolean();

        Thread thread = starter.startWithShortcut(() -> executed.set(true));
        thread.join();

        assertThat(thread.isVirtual()).isTrue();
        assertThat(executed).isTrue();
    }
}
