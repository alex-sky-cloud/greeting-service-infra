package ru.interview.loom.lessons.lesson05;

import java.time.Duration;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Задание урока 5. Счётчик, который защищён {@code ReentrantLock}, а не {@code synchronized}.
 *
 * <p>В классе должно быть поле типа {@code ReentrantLock}. Методы с ключевым словом
 * {@code synchronized} в классе не нужны.</p>
 *
 * <p>Счётчик только увеличивается и отдаёт своё значение. Ограниченное ожидание замка
 * лежит в {@link TimedCounterIncrement}, а удержание замка в {@link CounterLockHolder}.
 * Оба класса берут замок через метод {@code lock()}.</p>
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
     * Возвращает замок счётчика. Другие классы урока берут тот же замок, чтобы работать с этим же счётчиком.
     *
     * @return замок счётчика
     */
    ReentrantLock lock() {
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
