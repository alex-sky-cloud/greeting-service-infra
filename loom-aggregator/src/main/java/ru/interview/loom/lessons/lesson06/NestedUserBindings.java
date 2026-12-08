package ru.interview.loom.lessons.lesson06;

import java.util.List;

/**
 * Задание урока 6. Вложенная привязка пользователя.
 *
 * <p>Класс работает с {@link UserContext}, который передали в конструктор.</p>
 *
 * <p>Решение проверяет тест {@code Lesson06NestedBindingsExerciseTest}.</p>
 */
public class NestedUserBindings {

    private final UserContext context;

    public NestedUserBindings(UserContext context) {
        this.context = context;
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
