package ru.interview.loom.lessons.lesson02.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 2. Каждый тест показывает один способ создать виртуальный поток: строитель, короткий способ или фабрику.
 */
class Lesson02ExamplesTest {

    @Test
    void builderCreatesAndStartsThread() throws InterruptedException {
        AtomicBoolean executed = new AtomicBoolean();
        Thread thread = Thread.ofVirtual().start(() -> executed.set(true));
        thread.join();

        assertThat(executed).isTrue();
        assertThat(thread.isVirtual()).isTrue();
    }

    @Test
    void unstartedThreadWaitsForStart() throws InterruptedException {
        AtomicBoolean executed = new AtomicBoolean();
        Thread thread = Thread.ofVirtual().unstarted(() -> executed.set(true));

        assertThat(thread.getState()).isEqualTo(Thread.State.NEW);
        assertThat(executed).isFalse();

        thread.start();
        thread.join();

        assertThat(executed).isTrue();
    }

    @Test
    void builderSetsName() throws InterruptedException {
        Thread thread = Thread.ofVirtual().name("report-worker").start(() -> { });
        thread.join();

        assertThat(thread.getName()).isEqualTo("report-worker");
    }

    @Test
    void shortcutStartsVirtualThread() throws InterruptedException {
        AtomicBoolean executed = new AtomicBoolean();
        Thread thread = Thread.startVirtualThread(() -> executed.set(true));
        thread.join();

        assertThat(executed).isTrue();
        assertThat(thread.isVirtual()).isTrue();
    }

    @Test
    void factoryNumbersThreads() {
        ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

        Thread first = factory.newThread(() -> { });
        Thread second = factory.newThread(() -> { });

        assertThat(first.getName()).isEqualTo("worker-0");
        assertThat(second.getName()).isEqualTo("worker-1");
        assertThat(first.getState()).isEqualTo(Thread.State.NEW);
    }
}
