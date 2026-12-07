package ru.interview.loom.lessons.lesson06;

import java.util.List;
import java.util.concurrent.Callable;

/**
 * Задание урока 6. Текущий пользователь, который передаётся через {@code ScopedValue}.
 *
 * <p>В классе должно быть поле {@code ScopedValue<String>}. Значение привязывается на время вызова.
 * Если привязки нет, текущий пользователь называется {@code anonymous}.</p>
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

    /**
     * Для каждого идентификатора запускает виртуальный поток, который выполняет {@code currentUser()}
     * внутри {@code callAs(userId, ...)}. Результаты идут в порядке идентификаторов.
     *
     * @param userIds идентификаторы пользователей
     * @return что увидел каждый поток
     * @throws InterruptedException если ожидание прервали
     */
    public List<String> usersSeenByVirtualThreads(List<String> userIds) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Возвращает три значения текущего пользователя по порядку.
     * Первое значение читается внутри внешней привязки.
     * Второе значение читается внутри вложенной привязки.
     * Третье значение читается снова во внешней привязке, после выхода из вложенной.
     *
     * @param outerUser внешний пользователь
     * @param innerUser вложенный пользователь
     * @return список из трёх значений
     * @throws Exception если действие бросило исключение
     */
    public List<String> nestedBindings(String outerUser, String innerUser) throws Exception {
        throw new UnsupportedOperationException("TODO");
    }
}
