package ru.interview.loom.lessons.lesson02;

import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * Задание урока 2. Запуск задач в {@code Executors.newVirtualThreadPerTaskExecutor()}.
 *
 * <p>Решение проверяет тест {@code Lesson02ExecutorExerciseTest}.</p>
 */
public class ExecutorVirtualThreadRunner {

    /**
     * Запускает заданное число задач через {@code Executors.newVirtualThreadPerTaskExecutor()}.
     * Каждая задача возвращает {@code Thread.currentThread().isVirtual()}.
     * Результаты идут в порядке запуска задач.
     *
     * @param taskCount число задач
     * @return что увидела каждая задача
     * @throws InterruptedException если ожидание результата прервали
     * @throws ExecutionException   если задача завершилась ошибкой
     */
    public List<Boolean> runInExecutor(int taskCount) throws InterruptedException, ExecutionException {
        throw new UnsupportedOperationException("TODO");
    }
}
