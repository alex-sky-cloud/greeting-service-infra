package ru.interview.loom.lessons.lesson02;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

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

        CopyOnWriteArrayList<Boolean> result = new CopyOnWriteArrayList<>();

        List<Future<Boolean>> futures = new ArrayList<>();

        ThreadFactory executorVirtualThread = Thread.ofVirtual().name("executor virtual thread", 1).factory();

        try(ExecutorService executor = Executors.newThreadPerTaskExecutor(executorVirtualThread)) {
            for (int i = 0; i < taskCount; i++) {
                Future<Boolean> future = executor.submit(() -> Thread.currentThread().isVirtual());
                futures.add(future);
            }

        }

        for (Future<Boolean> future : futures) {
            result.add(future.get());
        }

        return result;
    }
}
