package ru.interview.loom.lessons.lesson06;

import java.util.concurrent.Callable;

/**
 * Задание урока 6. Текущий пользователь, который передаётся через {@code ScopedValue}.
 *
 * <p>В классе должно быть поле {@code ScopedValue<String>}. Значение привязывается на время вызова.
 * Если привязки нет, текущий пользователь называется {@code anonymous}.</p>
 *
 * <p>Проверки поверх этого класса лежат рядом: {@link VirtualThreadUserProbe} и {@link NestedUserBindings}.</p>
 *
 * <p>Решение проверяет тест {@code Lesson06ExerciseTest}.</p>
 */
public class UserContext {

    /**
     * Выполняет действие, пока к имени пользователя привязано значение {@code userId}.
     *
     * @param userId идентификатор пользователя
     * @param action действие
     * @param <T>    тип результата
     * @return результат действия
     * @throws Exception если действие бросило исключение
     */
    public <T> T callAs(String userId, Callable<T> action) throws Exception {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Возвращает текущего пользователя или {@code anonymous}, если привязки нет.
     *
     * @return идентификатор пользователя
     */
    public String currentUser() {
        throw new UnsupportedOperationException("TODO");
    }
}
