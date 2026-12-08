package ru.interview.loom.lessons.lesson03;

import java.time.Duration;

/**
 * Задание урока 3. Много блокирующих задач без пула потоков. Класс считает, сколько разных потоков выполнили задачи.
 *
 * <p>Каждая задача должна получить свой собственный виртуальный поток.
 * Пул фиксированного размера здесь не нужен.</p>
 *
 * <p>Решение проверяет тест {@code Lesson03DistinctThreadsExerciseTest}.</p>
 */
public class DistinctThreadCounter {

    /**
     * Запускает заданное число задач. Каждая задача запоминает идентификатор своего потока и спит {@code pause}.
     *
     * @param taskCount число задач
     * @param pause     сколько спит каждая задача
     * @return число разных потоков, которые выполнили задачи
     * @throws InterruptedException если ожидание прервали
     */
    public int countDistinctThreads(int taskCount, Duration pause) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }
}
