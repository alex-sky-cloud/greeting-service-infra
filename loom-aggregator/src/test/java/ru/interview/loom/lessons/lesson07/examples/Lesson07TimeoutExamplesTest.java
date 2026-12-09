package ru.interview.loom.lessons.lesson07.examples;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 7. Показывают таймаут Future и отмену задач.
 */
class Lesson07TimeoutExamplesTest {

    /**
     * Показывает, что get() с таймаутом бросает TimeoutException, а задача продолжает работать.
     * В консоли смотрите: после таймаута finished = false, потом задача доработала сама. Это утечка работы.
     */
    @Test
    void getWithTimeoutThrowsButTaskKeepsRunning() throws Exception {
        // Объявляем флаг завершения задачи
        AtomicBoolean finished = new AtomicBoolean();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // Отправляем медленную задачу на 500 мс
            Future<String> slow = executor.submit(() -> {
                Thread.sleep(500);

                finished.set(true);

                return "готово";
            });

            // Ждём только 100 мс
            try {
                slow.get(100, TimeUnit.MILLISECONDS);
            } catch (TimeoutException exception) {
                System.out.println("get(100 мс) бросил " + exception.getClass().getSimpleName());
            }

            System.out.println("Сразу после таймаута finished = " + finished.get());

            // Задачу никто не отменял, ждём её результат
            System.out.println("get() без таймаута вернул: " + slow.get());
        }

        System.out.println("В конце finished = " + finished.get());
    }

    /**
     * Показывает, что get(0) у готового Future всё равно отдаёт результат.
     * В консоли смотрите: результат быстро.
     */
    @Test
    void getOfCompletedFutureIgnoresZeroTimeout() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // Отправляем быструю задачу и ждём, пока она завершится
            Future<String> quick = executor.submit(() -> "быстро");

            Thread.sleep(100);

            // Запрашиваем результат с нулевым таймаутом
            System.out.println("isDone() = " + quick.isDone());
            System.out.println("get(0 мс) вернул: " + quick.get(0, TimeUnit.MILLISECONDS));
        }
    }

    /**
     * Показывает cancel(true), который прерывает выполняющуюся задачу.
     * В консоли смотрите: задача получила прерывание, isCancelled() = true.
     */
    @Test
    void cancelWithInterruptStopsTask() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // Отправляем задачу, которая спит 10 секунд и сообщает о прерывании
            Future<String> slow = executor.submit(() -> {
                try {
                    Thread.sleep(10_000);
                } catch (InterruptedException interrupted) {
                    System.out.println("Внутри задачи: сон прерван");

                    throw interrupted;
                }

                return "поздно";
            });

            // Даём задаче заснуть
            Thread.sleep(100);

            // Отменяем с прерыванием
            slow.cancel(true);

            // Ждём, пока задача напечатает сообщение, и печатаем состояние
            Thread.sleep(100);

            System.out.println("isCancelled() = " + slow.isCancelled());
        }
    }

    /**
     * Показывает shutdownNow(), который прерывает все выполняющиеся задачи.
     * В консоли смотрите: задача получила прерывание, executor завершился.
     */
    @Test
    void shutdownNowInterruptsEveryRunningTask() throws Exception {
        // Создаём executor и отправляем задачу, которая спит 10 секунд
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

        executor.submit(() -> {
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException interrupted) {
                System.out.println("Внутри задачи: сон прерван");
            }

            return "первый";
        });

        // Даём задаче заснуть
        Thread.sleep(100);

        // Прерываем все задачи
        executor.shutdownNow();

        // Ждём завершения executor и печатаем результат
        boolean terminated = executor.awaitTermination(2, TimeUnit.SECONDS);

        System.out.println("executor завершился: " + terminated);
    }
}
