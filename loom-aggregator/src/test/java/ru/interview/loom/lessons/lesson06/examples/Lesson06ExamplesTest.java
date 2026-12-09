package ru.interview.loom.lessons.lesson06.examples;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 6. Показывают ThreadLocal и InheritableThreadLocal.
 */
class Lesson06ExamplesTest {

    /**
     * Показывает, что у каждого потока своё значение ThreadLocal.
     * В консоли смотрите: в main значение main, в другом потоке null.
     */
    @Test
    void threadLocalKeepsSeparateValueInEveryThread() throws InterruptedException {
        // Создаём ThreadLocal и кладём значение в основном потоке
        ThreadLocal<String> user = new ThreadLocal<>();

        user.set("main");

        // Объявляем место для значения, которое увидит другой поток
        AtomicReference<String> seenInOtherThread = new AtomicReference<>("не менялось");

        // Запускаем другой поток, который читает ThreadLocal
        Thread other = Thread.ofVirtual().start(() -> seenInOtherThread.set(user.get()));

        // Ждём завершения
        other.join();

        // Печатаем значения
        System.out.println("В основном потоке: " + user.get());
        System.out.println("В другом потоке: " + seenInOtherThread.get());
    }

    /**
     * Показывает, что InheritableThreadLocal копируется в дочерний поток при старте.
     * В консоли смотрите: дочерний поток видит alice.
     */
    @Test
    void inheritableThreadLocalIsCopiedIntoChildAtStart() throws InterruptedException {
        // Создаём InheritableThreadLocal и кладём значение
        InheritableThreadLocal<String> user = new InheritableThreadLocal<>();

        user.set("alice");

        // Объявляем место для значения дочернего потока
        AtomicReference<String> seenInChild = new AtomicReference<>();

        // Запускаем дочерний поток
        Thread child = Thread.ofVirtual().start(() -> seenInChild.set(user.get()));

        // Ждём завершения
        child.join();

        // Печатаем значение
        System.out.println("Дочерний поток увидел: " + seenInChild.get());
    }

    /**
     * Показывает отказ от наследования через inheritInheritableThreadLocals(false).
     * В консоли смотрите: дочерний поток видит null.
     */
    @Test
    void childCanRefuseToInheritThreadLocals() throws InterruptedException {
        // Создаём InheritableThreadLocal и кладём значение
        InheritableThreadLocal<String> user = new InheritableThreadLocal<>();

        user.set("alice");

        // Объявляем место для значения дочернего потока
        AtomicReference<String> seenInChild = new AtomicReference<>("не менялось");

        // Запускаем дочерний поток, который отказывается наследовать значения
        Thread child = Thread.ofVirtual().inheritInheritableThreadLocals(false)
                .start(() -> seenInChild.set(user.get()));

        // Ждём завершения
        child.join();

        // Печатаем значение
        System.out.println("Дочерний поток без наследования увидел: " + seenInChild.get());
    }
}
