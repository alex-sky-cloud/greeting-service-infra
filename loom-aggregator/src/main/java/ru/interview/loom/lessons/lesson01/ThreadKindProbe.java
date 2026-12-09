package ru.interview.loom.lessons.lesson01;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Задание урока 1. Класс узнаёт, какой поток выполняет код: виртуальный или платформенный.
 *
 * <p>Метод запускает поток из переданного строителя, спрашивает у потока изнутри
 * {@code Thread.currentThread()} и возвращает ответ в основной поток. Ответ нужно передать
 * между потоками, например через {@code AtomicBoolean}. Перед возвратом поток нужно дождаться
 * методом {@code join}.</p>
 *
 * <p>Другие вопросы к потоку задают классы {@link ThreadDaemonProbe} и {@link CarrierNameProbe}.</p>
 *
 * <p>Решение проверяет тест {@code Lesson01ExerciseTest}.</p>
 */
public class ThreadKindProbe {

    /**
     * Запускает поток из строителя и возвращает то, что поток увидел через {@code isVirtual()}.
     *
     * @param builder строитель потока, например {@code Thread.ofVirtual()}
     * @return ответ {@code isVirtual()} изнутри запущенного потока
     * @throws InterruptedException если ожидание потока прервали
     */
    public boolean isVirtualInside(Thread.Builder builder) throws InterruptedException {

        AtomicBoolean isVirtualInside = new AtomicBoolean(false);

        Thread start = builder.start(
                () -> isVirtualInside.set(Thread.currentThread().isVirtual()
                )
        );

        start.join();

        return isVirtualInside.get();
    }
}
