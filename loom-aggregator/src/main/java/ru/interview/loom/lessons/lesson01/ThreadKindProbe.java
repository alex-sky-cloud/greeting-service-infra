package ru.interview.loom.lessons.lesson01;

/**
 * Задание урока 1. Класс узнаёт, каким потоком выполняется код.
 *
 * <p>Каждый метод запускает поток из переданного строителя, спрашивает у потока изнутри
 * {@code Thread.currentThread()} и возвращает ответ в основной поток. Ответ нужно передать
 * между потоками, например через {@code AtomicBoolean}. Перед возвратом поток нужно дождаться
 * методом {@code join}.</p>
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
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Запускает поток из строителя и возвращает то, что поток увидел через {@code isDaemon()}.
     *
     * @param builder строитель потока
     * @return ответ {@code isDaemon()} изнутри запущенного потока
     * @throws InterruptedException если ожидание потока прервали
     */
    public boolean isDaemonInside(Thread.Builder builder) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Запускает виртуальный поток и возвращает имя его носителя.
     * Имя носителя стоит в строке {@code Thread.currentThread().toString()} после символа {@code @}.
     *
     * @return имя носителя, например {@code ForkJoinPool-1-worker-1}
     * @throws InterruptedException если ожидание потока прервали
     */
    public String carrierNameInsideVirtualThread() throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }
}
