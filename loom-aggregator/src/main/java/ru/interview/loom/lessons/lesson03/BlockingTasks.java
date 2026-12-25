package ru.interview.loom.lessons.lesson03;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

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

        ThreadFactory factory = Thread.ofVirtual().name("worker-", 1).factory();

        AtomicInteger count = new AtomicInteger(0);

        try (ExecutorService executorService = Executors.newThreadPerTaskExecutor(factory);) {

            for (int i = 0; i < taskCount; i++) {

                executorService.execute(() -> {
                    try {
                        Thread.sleep(pause);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }

                    count.incrementAndGet();
                });
            }
        }

        return count.get();
    }
}
