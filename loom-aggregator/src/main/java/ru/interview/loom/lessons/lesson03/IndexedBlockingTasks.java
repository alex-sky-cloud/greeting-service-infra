package ru.interview.loom.lessons.lesson03;

import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Задание урока 3. Много блокирующих задач без пула потоков. Класс запускает задачи с номерами и суммирует номера.
 *
 * <p>Каждая задача должна получить свой собственный виртуальный поток.
 * Пул фиксированного размера здесь не нужен.</p>
 *
 * <p>Решение проверяет тест {@code Lesson03IndexedExerciseTest}.</p>
 */
public class IndexedBlockingTasks {

    /**
     * Запускает заданное число задач. Задача с номером {@code i} спит {@code pause} и возвращает {@code i}.
     * Номера идут с нуля.
     *
     * @param taskCount число задач
     * @param pause     сколько спит каждая задача
     * @return сумма всех номеров
     * @throws InterruptedException если ожидание прервали
     * @throws ExecutionException   если задача завершилась ошибкой
     */
    public long sumOfIndexes(int taskCount, Duration pause) throws InterruptedException, ExecutionException {

        int sum = 0;

        ThreadFactory factory = Thread.ofVirtual().name("worker-", 1).factory();

        List<Future<Integer>> futures = new ArrayList<>();

        try(ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)) {

            for(int i = 0; i < taskCount; i++){

                int step = i;
                Future<Integer> result = executor.submit(() -> {
                    try {
                        // У объекта Thread есть поле interrupted: true значит «этот поток просили остановить».
                        // Если interrupted уже true, sleep ставит его в false и бросает InterruptedException.
                        Thread.sleep(pause);
                        return step;
                    } catch (InterruptedException e) {
                        // sleep уже вышел из ожидания и перед исключением сбросил interrupted в false.
                        // interrupt() снова ставит interrupted в true. Это поле читает данный текущий поток, не главный и не Future.get().
                        // В этой лямбде после catch нет второго sleep: сразу throw, задача кончается.
                        // Выгода появилась бы, если бы этот же поток после catch снова вызвал sleep, take или join: при true он сразу выйдет.
                        // Без interrupt() поле останется false. Тогда такой следующий wait снова ждал бы, хотя поток уже просили остановить.
                        Thread.currentThread().interrupt();
                        // Задача не возвращает номер. Она заканчивается ошибкой. Future.get() увидит это исключение.
                        throw new RuntimeException(e);
                    }
                });

                futures.add(result);
            }
        }

        for(Future<Integer> result : futures){
            sum = sum + result.get();
        }


        return sum;
        
    }
}
