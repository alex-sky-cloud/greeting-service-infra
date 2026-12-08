package ru.interview.loom.lessons.lesson06;

import java.util.List;

/**
 * Задание урока 6. Каждый виртуальный поток видит своего пользователя.
 *
 * <p>Класс работает с {@link UserContext}, который передали в конструктор.</p>
 *
 * <p>Решение проверяет тест {@code Lesson06VirtualThreadsExerciseTest}.</p>
 */
public class VirtualThreadUserProbe {

    private final UserContext context;

    public VirtualThreadUserProbe(UserContext context) {
        this.context = context;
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
}
