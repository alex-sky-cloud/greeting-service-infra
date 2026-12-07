package ru.interview.loom.lessons.lesson02;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadFactory;

/**
 * Задание урока 2. Четыре способа создать виртуальные потоки.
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
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Запускает виртуальный поток коротким способом {@code Thread.startVirtualThread}.
     *
     * @param task что выполнить в потоке
     * @return запущенный поток
     */
    public Thread startWithShortcut(Runnable task) {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Возвращает фабрику виртуальных потоков с номерами в именах.
     * Первый поток получает имя {@code prefix + "0"}, второй {@code prefix + "1"} и так далее.
     *
     * @param prefix начало имени
     * @return фабрика, потоки которой не запущены
     */
    public ThreadFactory numberedFactory(String prefix) {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Запускает заданное число задач через {@code Executors.newVirtualThreadPerTaskExecutor()}.
     * Каждая задача возвращает {@code Thread.currentThread().isVirtual()}.
     * Результаты идут в порядке запуска задач.
     *
     * @param taskCount число задач
     * @return что увидела каждая задача
     * @throws InterruptedException если ожидание результата прервали
     * @throws ExecutionException   если задача завершилась ошибкой
     */
    public List<Boolean> runInExecutor(int taskCount) throws InterruptedException, ExecutionException {
        throw new UnsupportedOperationException("TODO");
    }
}
