package ru.interview.loom.lessons.lesson06.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 6. Тесты сравнивают ThreadLocal и ScopedValue.
 */
class Lesson06ExamplesTest {

    private static final ScopedValue<String> USER = ScopedValue.newInstance();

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

    @Test
    void scopedValueIsBoundOnlyInsideRun() {
        assertThat(USER.isBound()).isFalse();
        assertThat(USER.orElse("anonymous")).isEqualTo("anonymous");
        assertThatThrownBy(USER::get).isInstanceOf(NoSuchElementException.class);

        List<String> seen = new ArrayList<>();
        ScopedValue.where(USER, "alice").run(() -> seen.add(USER.get()));

        assertThat(seen).containsExactly("alice");
        assertThat(USER.isBound()).isFalse();
    }

    @Test
    void callReturnsResultOfAction() throws Exception {
        String result = ScopedValue.where(USER, "alice").call(() -> USER.get().toUpperCase());

        assertThat(result).isEqualTo("ALICE");
    }

    @Test
    void nestedBindingHidesOuterValueOnlyInsideInnerScope() {
        List<String> seen = new ArrayList<>();
        ScopedValue.where(USER, "alice").run(() -> {
            seen.add(USER.get());
            ScopedValue.where(USER, "bob").run(() -> seen.add(USER.get()));
            seen.add(USER.get());
        });

        assertThat(seen).containsExactly("alice", "bob", "alice");
    }

    @Test
    void plainChildThreadDoesNotSeeScopedValue() {
        AtomicReference<Boolean> boundInChild = new AtomicReference<>();
        ScopedValue.where(USER, "alice").run(() -> {
            Thread child = Thread.ofVirtual().start(() -> boundInChild.set(USER.isBound()));
            try {
                child.join();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });

        // Привязка живёт в потоке, который её создал. Другой поток её не видит
        assertThat(boundInChild.get()).isFalse();
    }
}
