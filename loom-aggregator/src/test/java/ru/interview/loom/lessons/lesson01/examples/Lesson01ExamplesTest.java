package ru.interview.loom.lessons.lesson01.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 1. Каждый тест показывает один тезис теории.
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

    @Test
    void runningVirtualThreadIsMountedOnCarrier() throws InterruptedException {
        AtomicReference<String> description = new AtomicReference<>();
        Thread thread = Thread.ofVirtual().start(() -> description.set(Thread.currentThread().toString()));
        thread.join();

        // Строка выглядит так VirtualThread[#31]/runnable@ForkJoinPool-1-worker-1
        // Часть после @ называет поток-носитель. Формат не входит в контракт и может измениться.
        assertThat(description.get()).startsWith("VirtualThread[").contains("@ForkJoinPool-");
    }

    @Test
    void manyVirtualThreadsShareFewCarriers() throws InterruptedException {
        int threadCount = 1_000;
        Set<String> carriers = ConcurrentHashMap.newKeySet();
        List<Thread> threads = new ArrayList<>();
        for (int index = 0; index < threadCount; index++) {
            threads.add(Thread.ofVirtual().start(() -> {
                String description = Thread.currentThread().toString();
                carriers.add(description.substring(description.indexOf('@') + 1));
            }));
        }
        for (Thread thread : threads) {
            thread.join();
        }

        assertThat(carriers).isNotEmpty().hasSizeLessThan(threadCount);
    }

    @Test
    void sleepingVirtualThreadIsJustTimedWaiting() throws InterruptedException {
        Thread sleeper = Thread.ofVirtual().start(() -> {
            try {
                Thread.sleep(Duration.ofSeconds(5));
            } catch (InterruptedException interrupted) {
                // Тест прервёт сон в конце
            }
        });
        Thread.sleep(Duration.ofMillis(200));

        assertThat(sleeper.getState()).isEqualTo(Thread.State.TIMED_WAITING);

        sleeper.interrupt();
        sleeper.join();
    }
}
