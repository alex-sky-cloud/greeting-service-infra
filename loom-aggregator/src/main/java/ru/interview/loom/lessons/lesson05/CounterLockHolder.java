package ru.interview.loom.lessons.lesson05;

/**
 * Задание урока 5. Удержание замка счётчика на время переданного кода.
 *
 * <p>Класс работает с замком того счётчика, который передали в конструктор.</p>
 *
 * <p>Решение проверяет тест {@code Lesson05TryIncrementExerciseTest}.</p>
 */
public class CounterLockHolder {

    private final LockedCounter counter;

    public CounterLockHolder(LockedCounter counter) {
        this.counter = counter;
    }

    /**
     * Берёт замок, выполняет переданный код и отпускает замок.
     *
     * @param whileHolding код, который выполняется под замком
     */
    public void holdLock(Runnable whileHolding) {
        throw new UnsupportedOperationException("TODO");
    }
}
