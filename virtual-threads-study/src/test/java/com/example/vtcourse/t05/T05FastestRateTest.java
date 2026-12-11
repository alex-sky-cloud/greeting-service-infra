package com.example.vtcourse.t05;

import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 05.2. Условие: {@code docs/virtual-threads-course/05-structured-concurrency-tasks.md}. */
@DisplayName("Задача 05.2. Курс валюты с самого быстрого зеркала")
class T05FastestRateTest {

    private static final Duration TIME_LIMIT = Duration.ofMillis(300);

    @Test
    @DisplayName("ответ быстрого зеркала, упавшее не мешает, медленное прервано")
    void fastestWins() throws Exception {
        RateMirror slow = new RateMirror("mirror-A", 600, "92.40");
        RateMirror fast = new RateMirror("mirror-B", 100, "92.35");
        RateMirror broken = new RateMirror("mirror-C", 10, null);
        T05StructuredTasks tasks = new T05StructuredTasks(new CustomerClients());

        Timed<String> result = Timing.measure(() -> tasks.fastestRate("USD", List.of(slow, fast, broken)));

        assertThat(result.value()).isEqualTo("92.35");
        assertThat(result.took()).isLessThan(TIME_LIMIT);
        assertThat(slow.stats().interruptedCount()).as("медленное зеркало прервано").isEqualTo(1);
        assertThat(slow.stats().inFlight()).isZero();
    }

    @Test
    @DisplayName("все зеркала упали — ошибка с причиной MirrorUnavailableException")
    void allFailed() {
        List<RateMirror> mirrors = List.of(
                new RateMirror("mirror-A", 20, null),
                new RateMirror("mirror-B", 40, null));
        T05StructuredTasks tasks = new T05StructuredTasks(new CustomerClients());

        Timed<Throwable> failure = Timing.measureFailure(() -> tasks.fastestRate("USD", mirrors));

        assertThat(Timing.causedBy(failure.value(), MirrorUnavailableException.class))
                .as("в причинах — MirrorUnavailableException, а не %s", failure.value())
                .isTrue();
    }
}
