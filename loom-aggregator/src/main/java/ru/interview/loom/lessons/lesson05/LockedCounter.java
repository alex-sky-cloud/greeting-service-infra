package ru.interview.loom.lessons.lesson05;

import java.time.Duration;

/**
 * Задание урока 5. Счётчик, который защищён {@code ReentrantLock}, а не {@code synchronized}.
 *
 * <p>В классе должно быть поле типа {@code ReentrantLock}. Методы с ключевым словом
 * {@code synchronized} в классе не нужны.</p>
 *
 * <p>Решение проверяет тест {@code Lesson05ExerciseTest}.</p>
 */
public class LockedCounter {

    /**
     * Под замком спит {@code slowStep}, затем увеличивает счётчик на единицу.
     *
     * @param slowStep сколько длится медленный шаг под замком
     * @throws InterruptedException если сон прервали
     */
    public void incrementWithSlowStep(Duration slowStep) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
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

    /**
     * Берёт замок, выполняет переданный код и отпускает замок.
     *
     * @param whileHolding код, который выполняется под замком
     */
    public void holdLock(Runnable whileHolding) {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Возвращает текущее значение счётчика.
     *
     * @return значение
     */
    public long value() {
        throw new UnsupportedOperationException("TODO");
    }
}
