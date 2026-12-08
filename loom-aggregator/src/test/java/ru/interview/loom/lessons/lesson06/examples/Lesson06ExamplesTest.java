package ru.interview.loom.lessons.lesson06.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 6. Тесты показывают ThreadLocal и InheritableThreadLocal.
 */
class Lesson06ExamplesTest {

    @Test
    void threadLocalKeepsSeparateValueInEveryThread() throws InterruptedException {
        ThreadLocal<String> user = new ThreadLocal<>();
        user.set("main");
        AtomicReference<String> seenInOtherThread = new AtomicReference<>("не менялось");

        Thread other = Thread.ofVirtual().start(() -> seenInOtherThread.set(user.get()));
        other.join();

        assertThat(user.get()).isEqualTo("main");
        assertThat(seenInOtherThread.get()).isNull();
    }

    @Test
    void inheritableThreadLocalIsCopiedIntoChildAtStart() throws InterruptedException {
        InheritableThreadLocal<String> user = new InheritableThreadLocal<>();
        user.set("alice");
        AtomicReference<String> seenInChild = new AtomicReference<>();

        Thread child = Thread.ofVirtual().start(() -> seenInChild.set(user.get()));
        child.join();

        assertThat(seenInChild.get()).isEqualTo("alice");
    }

    @Test
    void childCanRefuseToInheritThreadLocals() throws InterruptedException {
        InheritableThreadLocal<String> user = new InheritableThreadLocal<>();
        user.set("alice");
        AtomicReference<String> seenInChild = new AtomicReference<>("не менялось");

        Thread child = Thread.ofVirtual().inheritInheritableThreadLocals(false)
                .start(() -> seenInChild.set(user.get()));
        child.join();

        assertThat(seenInChild.get()).isNull();
    }
}
