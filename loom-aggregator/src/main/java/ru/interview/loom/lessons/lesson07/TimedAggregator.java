package ru.interview.loom.lessons.lesson07;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * Задание урока 7. Сбор результатов нескольких вызовов с общим таймаутом на {@code ExecutorService} и {@code Future}.
 *
 * <p>Решение проверяет тест {@code Lesson07ExerciseTest}.</p>
 */
public class TimedAggregator {

    /**
     * Запускает все вызовы одновременно в виртуальных потоках и собирает результаты в порядке вызовов.
     *
     * <p>Таймаут общий на все вызовы, а не на каждый. Если время вышло, метод бросает {@code TimeoutException}.
     * Перед выходом из метода все незавершённые вызовы должны быть прерваны.
     * Если вызов завершился ошибкой, метод бросает {@code ExecutionException}.</p>
     *
     * @param calls   вызовы
     * @param timeout общий таймаут
     * @return результаты в порядке вызовов
     * @throws InterruptedException если ожидание прервали
     * @throws ExecutionException   если вызов завершился ошибкой
     * @throws TimeoutException     если общее время вышло
     */
    public List<String> collectAll(List<Callable<String>> calls, Duration timeout)
            throws InterruptedException, ExecutionException, TimeoutException {
        throw new UnsupportedOperationException("TODO");
    }
}
