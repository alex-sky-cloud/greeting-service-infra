package ru.interview.loom.lessons.lesson02.examples;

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
 * Примеры к уроку 2. Показывают Executors.newVirtualThreadPerTaskExecutor().
 */
class Lesson02ExecutorExamplesTest {

    /**
     * Показывает, что executor запускает новый virtual thread на каждую задачу.
     * В консоли смотрите список thread id: все пять номеров разные.
     */
    @Test
    void executorStartsNewVirtualThreadForEveryTask() throws ExecutionException, InterruptedException {
        // Объявляем список результатов задач
        List<Future<Long>> futures = new ArrayList<>();

        // Открываем executor и отправляем пять задач в цикле, каждая возвращает id своего потока
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index = 0; index < 5; index++) {
                futures.add(executor.submit(() -> Thread.currentThread().threadId()));
            }
        }

        // Собираем id из результатов в цикле
        List<Long> threadIds = new ArrayList<>();

        for (Future<Long> future : futures) {
            threadIds.add(future.get());
        }

        // Печатаем id и число уникальных
        System.out.println("thread id задач: " + threadIds);
        System.out.println("Уникальных id: " + threadIds.stream().distinct().count());
    }

    /**
     * Показывает, что close() у executor ждёт завершения задач.
     * В консоли смотрите: после блока try флаг finished уже true.
     */
    @Test
    void executorCloseWaitsForTasks() {
        // Объявляем флаг завершения задачи
        AtomicBoolean finished = new AtomicBoolean();

        // Отправляем задачу, которая спит 300 мс, и выходим из блока try, где вызывается close()
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            executor.submit(() -> {
                Thread.sleep(300);

                finished.set(true);

                return null;
            });

            System.out.println("Задача отправлена, ждём close()");
        }

        // Печатаем состояние после close()
        System.out.println("close() вернулся, задача завершена: " + finished.get());
    }

    /**
     * Показывает executor с собственной ThreadFactory.
     * В консоли смотрите имя потока задачи: news-0.
     */
    @Test
    void executorWithFactoryUsesItsNames() throws ExecutionException, InterruptedException {
        // Создаём factory с именами news-0, news-1 и так далее
        ThreadFactory factory = Thread.ofVirtual().name("news-", 0).factory();

        // Запускаем задачу, которая возвращает имя своего потока
        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)) {
            String name = executor.submit(() -> Thread.currentThread().getName()).get();

            // Печатаем имя
            System.out.println("Имя потока внутри задачи: " + name);
        }
    }
}
