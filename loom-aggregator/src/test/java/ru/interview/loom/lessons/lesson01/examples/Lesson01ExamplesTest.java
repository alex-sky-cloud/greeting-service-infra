package ru.interview.loom.lessons.lesson01.examples;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 1. Показывают, чем virtual thread отличается от platform thread.
 */
class Lesson01ExamplesTest {

    /**
     * Показывает, что поток сам может узнать свой вид через isVirtual().
     * В консоли смотрите значение isVirtual() внутри задачи: для virtual thread будет true.
     */
    @Test
    void virtualThreadKnowsThatItIsVirtual() throws InterruptedException {
        // Объявляем флаг, в который задача запишет, какой поток её выполняет
        AtomicBoolean seenVirtual = new AtomicBoolean();

        // Запускаем virtual thread, который проверяет сам себя
        Thread thread = Thread.ofVirtual().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));

        // Ждём завершения потока
        thread.join();

        // Печатаем результат
        System.out.println("Запустили virtual thread через Thread.ofVirtual()");
        System.out.println("isVirtual() внутри задачи: " + seenVirtual.get());
    }

    /**
     * Показывает ту же проверку для platform thread.
     * В консоли смотрите значение isVirtual() внутри задачи: для platform thread будет false.
     */
    @Test
    void platformThreadKnowsThatItIsNotVirtual() throws InterruptedException {
        // Объявляем флаг с начальным значением true, чтобы увидеть, что задача его изменила
        AtomicBoolean seenVirtual = new AtomicBoolean(true);

        // Запускаем platform thread, который проверяет сам себя
        Thread thread = Thread.ofPlatform().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));

        // Ждём завершения потока
        thread.join();

        // Печатаем результат
        System.out.println("Запустили platform thread через Thread.ofPlatform()");
        System.out.println("isVirtual() внутри задачи: " + seenVirtual.get());
    }

    /**
     * Показывает, что virtual thread всегда daemon и это нельзя изменить.
     * В консоли смотрите isDaemon() и сообщение об исключении от setDaemon(false).
     */
    @Test
    void virtualThreadIsAlwaysDaemon() {
        // Создаём virtual thread, но не запускаем
        Thread thread = Thread.ofVirtual().unstarted(() -> { });

        // Печатаем, что поток daemon с самого начала
        System.out.println("isDaemon() у нового virtual thread: " + thread.isDaemon());

        // Пробуем сделать поток не daemon и печатаем, что произошло
        try {
            thread.setDaemon(false);
            System.out.println("setDaemon(false) прошёл без ошибки");
        } catch (IllegalArgumentException exception) {
            System.out.println("setDaemon(false) бросил " + exception.getClass().getSimpleName()
                    + ": " + exception.getMessage());
        }
    }

    /**
     * Показывает имя virtual thread по умолчанию.
     * В консоли смотрите getName() в кавычках: имя пустое, пока его не задали.
     */
    @Test
    void virtualThreadHasEmptyNameByDefault() {
        // Создаём virtual thread без имени
        Thread thread = Thread.ofVirtual().unstarted(() -> { });

        // Печатаем имя в кавычках, чтобы было видно пустую строку
        System.out.println("getName() без имени: \"" + thread.getName() + "\"");
        System.out.println("пустое ли имя: " + thread.getName().isEmpty());
    }
}
