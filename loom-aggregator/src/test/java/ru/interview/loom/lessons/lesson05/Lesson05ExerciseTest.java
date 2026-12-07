package ru.interview.loom.lessons.lesson05;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 5. Пока класс {@link LockedCounter} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson05ExerciseTest {

    @Test
    void hundredVirtualThreadsDoNotLoseIncrements() throws InterruptedException {
        LockedCounter counter = new LockedCounter();
        List<Thread> threads = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            threads.add(Thread.ofVirtual().start(() -> {
                try {
                    counter.incrementWithSlowStep(Duration.ofMillis(5));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        for (Thread thread : threads) {
            thread.join();
        }

        assertThat(counter.value()).isEqualTo(100L);
    }

    @Test
    void tryIncrementGivesUpWhileLockIsHeld() throws InterruptedException {
        LockedCounter counter = new LockedCounter();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofVirtual().start(() -> counter.holdLock(() -> {
            locked.countDown();
            awaitQuietly(release);
        }));
        assertThat(locked.await(5, TimeUnit.SECONDS)).as("holdLock должен взять замок").isTrue();

        boolean whileHeld = counter.tryIncrement(Duration.ofMillis(50));
        release.countDown();
        holder.join();
        boolean afterRelease = counter.tryIncrement(Duration.ofMillis(500));

        assertThat(whileHeld).isFalse();
        assertThat(afterRelease).isTrue();
        assertThat(counter.value()).isEqualTo(1L);
    }

    @Test
    void classUsesReentrantLockInsteadOfSynchronizedMethods() {
        boolean hasLockField = Arrays.stream(LockedCounter.class.getDeclaredFields())
                .anyMatch(field -> field.getType() == ReentrantLock.class);
        boolean hasSynchronizedMethod = Arrays.stream(LockedCounter.class.getDeclaredMethods())
                .map(Method::getModifiers)
                .anyMatch(Modifier::isSynchronized);

        assertThat(hasLockField).as("в классе нужно поле ReentrantLock").isTrue();
        assertThat(hasSynchronizedMethod).as("synchronized методы не нужны").isFalse();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
