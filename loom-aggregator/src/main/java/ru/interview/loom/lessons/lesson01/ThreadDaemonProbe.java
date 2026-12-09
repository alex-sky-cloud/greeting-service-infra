package ru.interview.loom.lessons.lesson01;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Задание урока 1. Класс узнаёт, является ли поток демоном.
 *
 * <p>Метод запускает поток из переданного строителя, спрашивает у потока изнутри
 * {@code Thread.currentThread()} и возвращает ответ в основной поток. Ответ нужно передать
 * между потоками, например через {@code AtomicBoolean}. Перед возвратом поток нужно дождаться
 * методом {@code join}.</p>
 *
 * <p>Решение проверяет тест {@code Lesson01DaemonExerciseTest}.</p>
 */
public class ThreadDaemonProbe {

    /**
     * Запускает поток из строителя и возвращает то, что поток увидел через {@code isDaemon()}.
     *
     * @param builder строитель потока
     * @return ответ {@code isDaemon()} изнутри запущенного потока
     * @throws InterruptedException если ожидание потока прервали
     */
    public boolean isDaemonInside(Thread.Builder builder) throws InterruptedException {


        AtomicReference<Boolean> daemonRef = new AtomicReference<>(false);

        Thread start = builder.start(
                () -> daemonRef.set(Thread.currentThread().isDaemon())
        );

        start.join();

        return daemonRef.get();
    }
}
