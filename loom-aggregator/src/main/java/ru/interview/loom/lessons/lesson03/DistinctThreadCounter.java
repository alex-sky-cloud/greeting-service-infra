package ru.interview.loom.lessons.lesson03;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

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

        Set<Long> threadIs = ConcurrentHashMap.newKeySet();


        ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

        try(ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)) {

            for(int i = 0; i < taskCount; i++){

                executor.execute(() -> {
                    try {
                        threadIs.add(Thread.currentThread().threadId());
                        Thread.sleep(pause);

                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                });
            }
        }

        return threadIs.size();
    }
}
