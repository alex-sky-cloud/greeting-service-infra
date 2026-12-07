package ru.interview.loom.lessons.lesson08;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;

/**
 * Задание урока 8. Ручная версия того, что делает {@code StructuredTaskScope}.
 *
 * <p>Класс собирает результаты нескольких вызовов. Как только любой вызов упал,
 * остальные вызовы прерываются сразу, а метод бросает ошибку упавшего вызова.</p>
 *
 * <p>Решение проверяет тест {@code Lesson08ExerciseTest}.</p>
 */
public class FailFastAggregator {

    /**
     * Запускает все вызовы одновременно в виртуальных потоках и собирает результаты в порядке вызовов.
     *
     * <p>Если вызов завершился ошибкой, метод сразу прерывает остальные вызовы
     * и бросает {@code ExecutionException} с причиной упавшего вызова.
     * Ждать остальные вызовы до конца не нужно.</p>
     *
     * @param calls вызовы
     * @return результаты в порядке вызовов
     * @throws InterruptedException если ожидание прервали
     * @throws ExecutionException   если любой вызов завершился ошибкой
     */
    public List<String> collectOrFailFast(List<Callable<String>> calls)
            throws InterruptedException, ExecutionException {
        throw new UnsupportedOperationException("TODO");
    }
}
