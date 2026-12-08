package ru.interview.loom.lessons.lesson04.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import org.junit.jupiter.api.Test;
import ru.interview.loom.lessons.ConcurrencyMeter;

/**
 * Примеры к уроку 4. Тесты показывают, как Semaphore ограничивает число одновременных задач.
 */
class Lesson04ExamplesTest {

    @Test
    void withoutLimitManyTasksRunTogether() {
        ConcurrencyMeter meter = new ConcurrencyMeter();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 50; index++) {
                executor.submit(meter.task(Duration.ofMillis(300)));
            }
        }

        assertThat(meter.completed()).isEqualTo(50);
        assertThat(meter.maxRunning()).isGreaterThan(10);
    }

    @Test
    void semaphoreKeepsAtMostFiveTasksRunning() {
        ConcurrencyMeter meter = new ConcurrencyMeter();
        Semaphore permits = new Semaphore(5);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 50; index++) {
                executor.submit(() -> {
                    permits.acquire();
                    try {
                        meter.task(Duration.ofMillis(30)).run();
                    } finally {
                        permits.release();
                    }
                    return null;
                });
            }
        }

        assertThat(meter.completed()).isEqualTo(50);
        assertThat(meter.maxRunning()).isBetween(2, 5);
    }

    @Test
    void thousandWaitingThreadsAreFine() {
        ConcurrencyMeter meter = new ConcurrencyMeter();
        Semaphore permits = new Semaphore(10);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 1_000; index++) {
                executor.submit(() -> {
                    permits.acquire();
                    try {
                        meter.task(Duration.ofMillis(5)).run();
                    } finally {
                        permits.release();
                    }
                    return null;
                });
            }
        }

        // Девятьсот девяносто потоков ждали разрешение, и ни один не занимал поток ОС
        assertThat(meter.completed()).isEqualTo(1_000);
        assertThat(meter.maxRunning()).isLessThanOrEqualTo(10);
    }
}
