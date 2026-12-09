package ru.interview.loom.lessons.lesson01;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Задание урока 1. Класс узнаёт имя потока-носителя, на котором выполняется виртуальный поток.
 *
 * <p>Метод запускает виртуальный поток, спрашивает у него изнутри {@code Thread.currentThread()}
 * и возвращает ответ в основной поток. Ответ нужно передать между потоками,
 * например через {@code AtomicReference}. Перед возвратом поток нужно дождаться методом {@code join}.</p>
 *
 * <p>Решение проверяет тест {@code Lesson01CarrierExerciseTest}.</p>
 */
public class CarrierNameProbe {

    /**
     * Запускает виртуальный поток и возвращает имя его носителя.
     * Имя носителя стоит в строке {@code Thread.currentThread().toString()} после символа {@code @}.
     *
     * @return имя носителя, например {@code ForkJoinPool-1-worker-1}
     * @throws InterruptedException если ожидание потока прервали
     */
    public String carrierNameInsideVirtualThread() throws InterruptedException {

        AtomicReference<String> carrierName = new AtomicReference<>();

        Thread start = Thread.ofVirtual()
                .name("worker")
                .start(
                        () -> {

                            String description = Thread.currentThread().toString();
                            String descriptionClean = description.substring(description.indexOf('@') + 1);
                            carrierName.set(descriptionClean);
                        }
                );
       start.join();

        return carrierName.get();
    }
}
