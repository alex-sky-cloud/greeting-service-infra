package ru.interview.loom.lessons.lesson02;

/**
 * Задание урока 2. Основной способ создать виртуальный поток: строитель {@code Thread.ofVirtual()}.
 *
 * <p>Остальные способы лежат рядом: {@link ShortcutVirtualThreadStarter}, {@link VirtualThreadFactories}
 * и {@link ExecutorVirtualThreadRunner}.</p>
 *
 * <p>Решение проверяет тест {@code Lesson02ExerciseTest}.</p>
 */
public class VirtualThreadCreation {

    /**
     * Создаёт и сразу запускает виртуальный поток с заданным именем через {@code Thread.ofVirtual()}.
     *
     * @param name имя потока
     * @param task что выполнить в потоке
     * @return запущенный поток
     */
    public Thread startNamed(String name, Runnable task) {

        return Thread.ofVirtual()
                .name(name)
                .start(task);
    }
}
