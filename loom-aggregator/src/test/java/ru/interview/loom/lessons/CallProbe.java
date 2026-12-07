package ru.interview.loom.lessons;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Помощник тестов. Делает вызовы, которые спят, падают или сообщают о прерывании.
 */
public final class CallProbe {

    private final CountDownLatch interrupted = new CountDownLatch(1);

    /**
     * Вызов спит заданное время и возвращает результат. Если сон прервали, вызов запоминает это.
     *
     * @param result результат вызова
     * @param sleep  сколько спит вызов
     * @return вызов
     */
    public Callable<String> sleeping(String result, Duration sleep) {
        return () -> {
            try {
                Thread.sleep(sleep);
                return result;
            } catch (InterruptedException exception) {
                interrupted.countDown();
                throw exception;
            }
        };
    }

    /**
     * Вызов спит заданное время и затем бросает исключение.
     *
     * @param sleep   сколько спит вызов
     * @param failure исключение
     * @return вызов
     */
    public Callable<String> failingAfter(Duration sleep, Exception failure) {
        return () -> {
            Thread.sleep(sleep);
            throw failure;
        };
    }

    /**
     * Ждёт, пока какой-нибудь вызов из этого помощника получит прерывание.
     *
     * @param timeout сколько ждать
     * @return {@code true}, если прерывание пришло вовремя
     * @throws InterruptedException если ожидание прервали
     */
    public boolean awaitInterruption(Duration timeout) throws InterruptedException {
        return interrupted.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
    }
}
