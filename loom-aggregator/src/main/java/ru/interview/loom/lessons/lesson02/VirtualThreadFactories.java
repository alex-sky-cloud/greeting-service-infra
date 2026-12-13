package ru.interview.loom.lessons.lesson02;

import java.util.concurrent.ThreadFactory;

/**
 * Задание урока 2. Фабрики виртуальных потоков.
 *
 * <p>Решение проверяет тест {@code Lesson02FactoryExerciseTest}.</p>
 */
public class VirtualThreadFactories {

    /**
     * Возвращает фабрику виртуальных потоков с номерами в именах.
     * Первый поток получает имя {@code prefix + "0"}, второй {@code prefix + "1"} и так далее.
     *
     * @param prefix начало имени
     * @return фабрика, потоки которой не запущены
     */
    public ThreadFactory numberedFactory(String prefix) {

        return Thread.ofVirtual().name(prefix, 0).factory();
    }
}
