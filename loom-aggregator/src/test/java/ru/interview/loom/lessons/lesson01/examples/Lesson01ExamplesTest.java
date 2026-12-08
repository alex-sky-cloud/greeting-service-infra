package ru.interview.loom.lessons.lesson01.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 1. Тесты показывают, чем виртуальный поток отличается от платформенного.
 */
class Lesson01ExamplesTest {

    @Test
    void virtualThreadKnowsThatItIsVirtual() throws InterruptedException {
        AtomicBoolean seenVirtual = new AtomicBoolean();
        Thread thread = Thread.ofVirtual().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
        thread.join();

        assertThat(seenVirtual).isTrue();
    }

    @Test
    void platformThreadKnowsThatItIsNotVirtual() throws InterruptedException {
        AtomicBoolean seenVirtual = new AtomicBoolean(true);
        Thread thread = Thread.ofPlatform().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
        thread.join();

        assertThat(seenVirtual).isFalse();
    }

    @Test
    void virtualThreadIsAlwaysDaemon() {
        Thread thread = Thread.ofVirtual().unstarted(() -> { });

        assertThat(thread.isDaemon()).isTrue();
        assertThatThrownBy(() -> thread.setDaemon(false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void virtualThreadHasEmptyNameByDefault() {
        Thread thread = Thread.ofVirtual().unstarted(() -> { });

        assertThat(thread.getName()).isEmpty();
    }
}
