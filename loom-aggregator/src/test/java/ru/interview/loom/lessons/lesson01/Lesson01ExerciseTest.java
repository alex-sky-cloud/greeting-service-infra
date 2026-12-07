package ru.interview.loom.lessons.lesson01;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 1. Пока класс {@link ThreadKindProbe} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson01ExerciseTest {

    private final ThreadKindProbe probe = new ThreadKindProbe();

    @Test
    void virtualBuilderGivesVirtualThread() throws InterruptedException {
        assertThat(probe.isVirtualInside(Thread.ofVirtual())).isTrue();
    }

    @Test
    void platformBuilderGivesPlatformThread() throws InterruptedException {
        assertThat(probe.isVirtualInside(Thread.ofPlatform())).isFalse();
    }

    @Test
    void virtualThreadIsDaemonEvenWhenNobodyAsked() throws InterruptedException {
        assertThat(probe.isDaemonInside(Thread.ofVirtual())).isTrue();
    }

    @Test
    void platformThreadIsDaemonOnlyWhenAsked() throws InterruptedException {
        assertThat(probe.isDaemonInside(Thread.ofPlatform().daemon(true))).isTrue();
        assertThat(probe.isDaemonInside(Thread.ofPlatform().daemon(false))).isFalse();
    }

    @Test
    void virtualThreadRunsOnForkJoinCarrier() throws InterruptedException {
        assertThat(probe.carrierNameInsideVirtualThread()).startsWith("ForkJoinPool-").contains("worker");
    }
}
