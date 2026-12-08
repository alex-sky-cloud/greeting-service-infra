package ru.interview.loom.lessons.lesson03.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 3. Тест показывает тысячу потребителей, которые ждут очередь без пула потоков.
 */
class Lesson03QueueExamplesTest {

    @Test
    void thousandConsumersWaitOnQueueWithoutPool() throws ExecutionException, InterruptedException {
        BlockingQueue<Integer> queue = new LinkedBlockingQueue<>();
        List<Future<Integer>> consumers = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 1_000; index++) {
                consumers.add(executor.submit(queue::take));
            }
            // Тысяча потоков уже ждёт в take(). Теперь кладём в очередь числа.
            for (int number = 1; number <= 1_000; number++) {
                queue.put(number);
            }
        }
        int sum = 0;
        for (Future<Integer> consumer : consumers) {
            sum += consumer.get();
        }

        assertThat(sum).isEqualTo(500_500);
    }
}
