package ru.interview.loom.lessons.lesson05;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 5. Пока классы {@link TimedCounterIncrement} и {@link CounterLockHolder} не написаны, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson05TryIncrementExerciseTest {

    @Test
    void tryIncrementGivesUpWhileLockIsHeld() throws InterruptedException {
        LockedCounter counter = new LockedCounter();
        TimedCounterIncrement timedIncrement = new TimedCounterIncrement(counter);
        CounterLockHolder lockHolder = new CounterLockHolder(counter);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofVirtual().start(() -> lockHolder.holdLock(() -> {
            locked.countDown();
            awaitQuietly(release);
        }));
        assertThat(locked.await(5, TimeUnit.SECONDS)).as("holdLock должен взять замок").isTrue();

        boolean whileHeld = timedIncrement.tryIncrement(Duration.ofMillis(50));
        release.countDown();
        holder.join();
        boolean afterRelease = timedIncrement.tryIncrement(Duration.ofMillis(500));

        assertThat(whileHeld).isFalse();
        assertThat(afterRelease).isTrue();
        assertThat(counter.value()).isEqualTo(1L);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
