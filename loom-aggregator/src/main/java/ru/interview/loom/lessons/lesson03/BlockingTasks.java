package ru.interview.loom.lessons.lesson03;

import java.time.Duration;
import java.util.concurrent.ExecutionException;

/**
 * Задание урока 3. Много блокирующих задач без пула потоков.
 *
 * <p>Каждая задача должна получить свой собственный виртуальный поток.
 * Пул фиксированного размера здесь не нужен.</p>
 *
 * <p>Решение проверяет тест {@code Lesson03ExerciseTest}.</p>
 */
public class BlockingTasks {

    /**
     * Запускает заданное число задач. Каждая задача спит {@code pause} и завершается.
     *
     * @param taskCount число задач
     * @param pause     сколько спит каждая задача
     * @return число задач, которые завершились
     * @throws InterruptedException если ожидание прервали
     */
    public int runAll(int taskCount, Duration pause) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Запускает заданное число задач. Задача с номером {@code i} спит {@code pause} и возвращает {@code i}.
     * Номера идут с нуля.
     *
     * @param taskCount число задач
     * @param pause     сколько спит каждая задача
     * @return сумма всех номеров
     * @throws InterruptedException если ожидание прервали
     * @throws ExecutionException   если задача завершилась ошибкой
     */
    public long sumOfIndexes(int taskCount, Duration pause) throws InterruptedException, ExecutionException {
        throw new UnsupportedOperationException("TODO");
    }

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
