package ru.interview.loom.lessons.lesson02.examples;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 2. Каждый тест показывает один способ создать virtual thread: builder, shortcut или factory.
 */
class Lesson02ExamplesTest {

    /**
     * Показывает создание и запуск через builder.
     * В консоли смотрите: задача выполнилась, поток virtual.
     */
    @Test
    void builderCreatesAndStartsThread() throws InterruptedException {
        // Объявляем флаг выполнения задачи
        AtomicBoolean executed = new AtomicBoolean();

        // Создаём и сразу запускаем virtual thread через builder
        Thread thread = Thread.ofVirtual().start(() -> executed.set(true));

        // Ждём завершения
        thread.join();

        // Печатаем результат
        System.out.println("Задача выполнилась: " + executed.get());
        System.out.println("isVirtual(): " + thread.isVirtual());
    }

    /**
     * Показывает, что unstarted() только создаёт поток, а start() его запускает.
     * В консоли смотрите состояние NEW и флаг false до start(), затем true после join().
     */
    @Test
    void unstartedThreadWaitsForStart() throws InterruptedException {
        // Объявляем флаг и создаём поток без запуска
        AtomicBoolean executed = new AtomicBoolean();

        Thread thread = Thread.ofVirtual().unstarted(() -> executed.set(true));

        // Печатаем состояние до start()
        System.out.println("До start(): состояние " + thread.getState() + ", задача выполнилась: " + executed.get());

        // Запускаем поток и ждём завершения
        thread.start();

        thread.join();

        // Печатаем состояние после join()
        System.out.println("После join(): состояние " + thread.getState() + ", задача выполнилась: " + executed.get());
    }

    /**
     * Показывает, как builder задаёт имя потока.
     * В консоли смотрите getName(): report-worker.
     */
    @Test
    void builderSetsName() throws InterruptedException {
        // Запускаем поток с именем
        Thread thread = Thread.ofVirtual().name("report-worker").start(() -> { });

        // Ждём завершения
        thread.join();

        // Печатаем имя
        System.out.println("getName(): " + thread.getName());
    }

    /**
     * Показывает короткий способ Thread.startVirtualThread().
     * В консоли смотрите: задача выполнилась, поток virtual.
     */
    @Test
    void shortcutStartsVirtualThread() throws InterruptedException {
        // Объявляем флаг выполнения задачи
        AtomicBoolean executed = new AtomicBoolean();

        // Запускаем virtual thread коротким способом
        Thread thread = Thread.startVirtualThread(() -> executed.set(true));

        // Ждём завершения
        thread.join();

        // Печатаем результат
        System.out.println("Задача выполнилась: " + executed.get());
        System.out.println("isVirtual(): " + thread.isVirtual());
    }

    /**
     * Показывает ThreadFactory, которая нумерует потоки.
     * В консоли смотрите имена worker-0 и worker-1 и состояние NEW: factory только создаёт потоки.
     */
    @Test
    void factoryNumbersThreads() {
        // Создаём factory с именем и счётчиком, который начинается с 0
        ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

        // Просим factory создать два потока
        Thread first = factory.newThread(() -> { });

        Thread second = factory.newThread(() -> { });

        // Печатаем имена и состояние
        System.out.println("Первый поток: " + first.getName() + ", состояние " + first.getState());
        System.out.println("Второй поток: " + second.getName() + ", состояние " + second.getState());
    }
}
