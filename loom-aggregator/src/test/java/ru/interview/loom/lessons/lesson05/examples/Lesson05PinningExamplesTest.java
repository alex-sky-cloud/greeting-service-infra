package ru.interview.loom.lessons.lesson05.examples;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 5. Показывают pinning на единственном carrier thread.
 */
class Lesson05PinningExamplesTest {

    /**
     * Показывает 4 virtual threads, которые спят по 300 мс внутри synchronized на одном carrier thread.
     * В консоли смотрите общее время. До Java 24 около 1200 мс из-за pinning. С Java 24 около 300 мс по JEP 491.
     */
    @Test
    void synchronizedPinsOnlyBeforeJava24() throws IOException, InterruptedException {
        // Запускаем PinProbe в режиме synchronized в отдельной JVM
        Duration elapsed = SingleCarrierRunner.run("synchronized");

        // Печатаем версию Java и время
        System.out.println("Версия Java: " + Runtime.version().feature());
        System.out.println("synchronized, 4 потока по 300 мс, общее время, мс: " + elapsed.toMillis());
    }

    /**
     * Показывает ту же пробу с ReentrantLock.
     * В консоли смотрите общее время: около 300 мс во всех версиях Java, потому что ReentrantLock не вызывает pinning.
     */
    @Test
    void reentrantLockNeverPinsOnSingleCarrier() throws IOException, InterruptedException {
        // Запускаем PinProbe в режиме lock в отдельной JVM
        Duration elapsed = SingleCarrierRunner.run("lock");

        // Печатаем время
        System.out.println("ReentrantLock, 4 потока по 300 мс, общее время, мс: " + elapsed.toMillis());
    }
}
