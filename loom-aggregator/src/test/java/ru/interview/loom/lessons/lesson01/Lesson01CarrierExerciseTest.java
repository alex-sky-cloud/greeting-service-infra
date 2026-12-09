package ru.interview.loom.lessons.lesson01;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 1. Пока класс {@link CarrierNameProbe} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson01CarrierExerciseTest {

    private final CarrierNameProbe probe = new CarrierNameProbe();

    @Test
    void virtualThreadRunsOnForkJoinCarrier() throws InterruptedException {

        assertThat(probe.carrierNameInsideVirtualThread()).startsWith("ForkJoinPool-").contains("worker");
    }
}
