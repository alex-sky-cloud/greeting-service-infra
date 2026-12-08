package ru.interview.loom.lessons.lesson05.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 5. Тесты показывают закрепление потока на единственном носителе.
 */
class Lesson05PinningExamplesTest {

    @Test
    void synchronizedPinsOnlyBeforeJava24() throws IOException, InterruptedException {
        Duration elapsed = SingleCarrierRunner.run("synchronized");

        // Четыре потока спят по 300 мс на единственном носителе
        if (Runtime.version().feature() >= 24) {
            // JEP 491: поток отпускает носитель даже внутри synchronized, потоки спят вместе
            assertThat(elapsed).isLessThan(Duration.ofMillis(900));
        } else {
            // До Java 24 поток внутри synchronized держит носитель, потоки спят по очереди
            assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1_200));
        }
    }

    @Test
    void reentrantLockNeverPinsOnSingleCarrier() throws IOException, InterruptedException {
        Duration elapsed = SingleCarrierRunner.run("lock");

        // Так во всех версиях Java с виртуальными потоками
        assertThat(elapsed).isLessThan(Duration.ofMillis(900));
    }
}
