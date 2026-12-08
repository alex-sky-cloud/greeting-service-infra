package ru.interview.loom.lessons.lesson05;

import java.time.Duration;

/**
 * Задание урока 5. Увеличение счётчика с ограниченным ожиданием замка.
 *
 * <p>Класс работает с замком того счётчика, который передали в конструктор.</p>
 *
 * <p>Решение проверяет тест {@code Lesson05TryIncrementExerciseTest}.</p>
 */
public class TimedCounterIncrement {

    private final LockedCounter counter;

    public TimedCounterIncrement(LockedCounter counter) {
        this.counter = counter;
    }

    /**
     * Ждёт замок не дольше {@code maxWait}. Если замок получен, увеличивает счётчик на единицу.
     *
     * @param maxWait сколько можно ждать замок
     * @return {@code true}, если счётчик увеличен
     * @throws InterruptedException если ожидание прервали
     */
    public boolean tryIncrement(Duration maxWait) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }
}
