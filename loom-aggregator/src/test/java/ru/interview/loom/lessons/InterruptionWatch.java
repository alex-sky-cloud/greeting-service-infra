package ru.interview.loom.lessons;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Помощник тестов. Запоминает, что какой-то вызов получил прерывание, и позволяет это дождаться.
 */
public final class InterruptionWatch {

    private final CountDownLatch interrupted = new CountDownLatch(1);

    /**
     * Запоминает, что вызов получил прерывание.
     */
    void recordInterruption() {
        interrupted.countDown();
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
