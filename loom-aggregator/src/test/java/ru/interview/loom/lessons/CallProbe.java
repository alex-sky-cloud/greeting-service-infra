package ru.interview.loom.lessons;

import java.time.Duration;
import java.util.concurrent.Callable;

/**
 * Помощник тестов. Делает вызовы, которые спят или падают.
 * О прерывании сна вызовы сообщают в {@link InterruptionWatch}.
 */
public final class CallProbe {

    private final InterruptionWatch interruptions;

    /**
     * Создаёт помощника, которому не нужно следить за прерываниями.
     */
    public CallProbe() {
        this(new InterruptionWatch());
    }

    /**
     * Создаёт помощника, который сообщает о прерванных вызовах заданному наблюдателю.
     *
     * @param interruptions наблюдатель за прерываниями
     */
    public CallProbe(InterruptionWatch interruptions) {
        this.interruptions = interruptions;
    }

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
                interruptions.recordInterruption();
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
}
