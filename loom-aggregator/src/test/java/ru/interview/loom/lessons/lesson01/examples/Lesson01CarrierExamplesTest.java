package ru.interview.loom.lessons.lesson01.examples;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 1. Показывают carrier threads и состояние спящего virtual thread.
 */
class Lesson01CarrierExamplesTest {

    /**
     * Показывает, на каком carrier thread выполняется virtual thread.
     * В консоли смотрите toString(): после символа @ стоит имя carrier thread из ForkJoinPool.
     * Номера могут отличаться от запуска к запуску.
     */
    @Test
    void runningVirtualThreadIsMountedOnCarrier() throws InterruptedException {
        // Объявляем ссылку, в которую задача положит описание своего потока
        AtomicReference<String> description = new AtomicReference<>();

        // Запускаем virtual thread, который записывает свой toString()
        Thread thread = Thread.ofVirtual().start(() -> description.set(Thread.currentThread().toString()));

        // Ждём завершения потока
        thread.join();

        // Печатаем описание и отдельно часть после @, то есть carrier thread
        String text = description.get();

        System.out.println("toString() внутри задачи: " + text);
        System.out.println("carrier thread: " + text.substring(text.indexOf('@') + 1));
    }

    /**
     * Показывает, что много virtual threads работают на малом числе carrier threads.
     * В консоли смотрите: virtual threads 1000, а carrier threads заметно меньше.
     */
    @Test
    void manyVirtualThreadsShareFewCarriers() throws InterruptedException {
        // Объявляем число потоков, множество имён carrier threads и список потоков
        int threadCount = 1_000;

        Set<String> carriers = ConcurrentHashMap.newKeySet();

        List<Thread> threads = new ArrayList<>();

        // Запускаем потоки в цикле: каждый записывает имя своего carrier thread
        for (int index = 0; index < threadCount; index++) {
            threads.add(Thread.ofVirtual().start(() -> {
                String description = Thread.currentThread().toString();

                carriers.add(description.substring(description.indexOf('@') + 1));
            }));
        }

        // Ждём каждый поток в цикле
        for (Thread thread : threads) {
            thread.join();
        }

        // Печатаем итоги
        System.out.println("Запущено virtual threads: " + threadCount);
        System.out.println("Использовано разных carrier threads: " + carriers.size());
        System.out.println("Имена carrier threads: " + carriers.stream().sorted().toList());
    }

    /**
     * Показывает состояние спящего virtual thread.
     * В консоли смотрите getState(): во время sleep это TIMED_WAITING, после join это TERMINATED.
     */
    @Test
    void sleepingVirtualThreadIsJustTimedWaiting() throws InterruptedException {
        // Запускаем virtual thread, который спит 5 секунд
        Thread sleeper = Thread.ofVirtual().start(() -> {
            try {
                Thread.sleep(Duration.ofSeconds(5));
            } catch (InterruptedException interrupted) {
                System.out.println("сон прерван, поток просыпается");
            }
        });

        // Даём потоку время заснуть и печатаем его состояние
        Thread.sleep(Duration.ofMillis(200));

        System.out.println("getState() во время sleep: " + sleeper.getState());

        // Прерываем сон и ждём завершения
        sleeper.interrupt();

        sleeper.join();

        // Печатаем состояние после завершения
        System.out.println("getState() после join: " + sleeper.getState());
    }
}
