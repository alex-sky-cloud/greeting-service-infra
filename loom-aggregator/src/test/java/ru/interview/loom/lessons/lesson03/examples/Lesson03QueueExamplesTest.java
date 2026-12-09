package ru.interview.loom.lessons.lesson03.examples;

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
 * Примеры к уроку 3. Показывают тысячу потребителей, которые ждут очередь без пула потоков.
 */
class Lesson03QueueExamplesTest {

    /**
     * Показывает 1000 virtual threads, которые ждут в queue.take(), пока им не положат числа.
     * В консоли смотрите сумму полученных чисел: 500500.
     */
    @Test
    void thousandConsumersWaitOnQueueWithoutPool() throws ExecutionException, InterruptedException {
        // Объявляем очередь и список результатов потребителей
        BlockingQueue<Integer> queue = new LinkedBlockingQueue<>();

        List<Future<Integer>> consumers = new ArrayList<>();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // Запускаем 1000 потребителей в цикле, каждый ждёт число в take()
            for (int index = 0; index < 1_000; index++) {
                consumers.add(executor.submit(queue::take));
            }

            System.out.println("Запущено потребителей: " + consumers.size() + ", все ждут в take()");

            // Кладём в очередь числа от 1 до 1000 в цикле
            for (int number = 1; number <= 1_000; number++) {
                queue.put(number);
            }
        }

        // Суммируем результаты потребителей в цикле
        int sum = 0;

        for (Future<Integer> consumer : consumers) {
            sum += consumer.get();
        }

        // Печатаем сумму
        System.out.println("Сумма чисел, которые получили потребители: " + sum);
    }
}
