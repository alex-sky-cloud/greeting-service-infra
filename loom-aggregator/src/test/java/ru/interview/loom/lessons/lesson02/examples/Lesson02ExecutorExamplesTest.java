package ru.interview.loom.lessons.lesson02.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 2. Тесты показывают {@code Executors.newVirtualThreadPerTaskExecutor()}.
 */
class Lesson02ExecutorExamplesTest {

    @Test
    void executorStartsNewVirtualThreadForEveryTask() throws ExecutionException, InterruptedException {
        List<Future<Long>> futures = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 5; index++) {
                futures.add(executor.submit(() -> Thread.currentThread().threadId()));
            }
        }
        List<Long> threadIds = new ArrayList<>();
        for (Future<Long> future : futures) {
            threadIds.add(future.get());
        }

        assertThat(threadIds).doesNotHaveDuplicates().hasSize(5);
    }

    @Test
    void executorCloseWaitsForTasks() {
        AtomicBoolean finished = new AtomicBoolean();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            executor.submit(() -> {
                Thread.sleep(300);
                finished.set(true);
                return null;
            });
        }

        // close() вернулся только после завершения задачи
        assertThat(finished).isTrue();
    }

    @Test
    void executorWithFactoryUsesItsNames() throws ExecutionException, InterruptedException {
        ThreadFactory factory = Thread.ofVirtual().name("news-", 0).factory();
        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)) {
            String name = executor.submit(() -> Thread.currentThread().getName()).get();

            assertThat(name).isEqualTo("news-0");
        }
    }
}
