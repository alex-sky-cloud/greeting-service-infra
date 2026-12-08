package ru.interview.loom.lessons.lesson03;

import java.time.Duration;

/**
 * Задание урока 3. Много блокирующих задач без пула потоков. Класс запускает задачи и считает завершённые.
 *
 * <p>Каждая задача должна получить свой собственный виртуальный поток.
 * Пул фиксированного размера здесь не нужен.</p>
 *
 * <p>Похожие задачи с другим результатом лежат рядом: {@link IndexedBlockingTasks}
 * и {@link DistinctThreadCounter}.</p>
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
}
