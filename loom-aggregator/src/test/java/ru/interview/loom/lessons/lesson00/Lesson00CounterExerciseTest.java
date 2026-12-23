package ru.interview.loom.lessons.lesson00;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания 1 урока 00. Пока класс {@link ParcelCounter} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson00CounterExerciseTest {

    private static final int WORKERS = 4;

    private static final int PARCELS_PER_WORKER = 100_000;

    @Test
    void fourWorkersAddWithoutLosingCounts() throws InterruptedException {
        ParcelCounter counter = new ParcelCounter();
        List<Thread> workers = new ArrayList<>();
        for (int number = 1; number <= WORKERS; number++) {
            Thread worker = Thread.ofPlatform().name("ParcelWorker-" + number).start(() -> {
                for (int parcel = 0; parcel < PARCELS_PER_WORKER; parcel++) {
                    counter.add(1);
                }
            });
            workers.add(worker);
        }
        for (Thread worker : workers) {
            worker.join();
        }

        assertThat(counter.value()).isEqualTo(WORKERS * PARCELS_PER_WORKER);
    }

    @Test
    void negativeAddThrowsAndLeavesCounterUsable() throws InterruptedException {
        ParcelCounter counter = new ParcelCounter();

        assertThatThrownBy(() -> counter.add(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(counter.value()).isZero();

        Thread worker = Thread.ofPlatform().name("ParcelWorker-1").start(() -> counter.add(3));
        worker.join();

        assertThat(counter.value()).isEqualTo(3);
    }
}
