package ru.interview.loom.lessons.lesson04;

import java.util.List;

/**
 * Задание урока 4. Ограничение параллелизма через {@code Semaphore}.
 *
 * <p>Решение проверяет тест {@code Lesson04ExerciseTest}.</p>
 */
public class LimitedRunner {

    /**
     * Выполняет все задачи в виртуальных потоках. Одновременно работает не больше {@code limit} задач.
     * Метод возвращается, когда все задачи закончены.
     * Если задача бросила исключение, остальные задачи всё равно должны выполниться.
     *
     * @param tasks задачи
     * @param limit наибольшее число одновременных задач
     * @throws InterruptedException если ожидание прервали
     */
    public void runAll(List<Runnable> tasks, int limit) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }
}
