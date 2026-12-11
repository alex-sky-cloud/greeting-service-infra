package com.example.vtcourse.common;

import java.time.Duration;
import java.util.concurrent.Callable;

/** Замер времени вызова в тестах. */
public final class Timing {

    private Timing() {
    }

    /** Выполняет вызов и возвращает его результат вместе со временем выполнения. */
    public static <T> Timed<T> measure(Callable<T> call) throws Exception {
        long start = System.nanoTime();
        T value = call.call();
        return new Timed<>(value, elapsedSince(start));
    }

    /** Время до выброса исключения; исключение возвращается тесту для проверки. */
    public static Timed<Throwable> measureFailure(Callable<?> call) {
        long start = System.nanoTime();
        try {
            call.call();
        } catch (Throwable failure) {
            return new Timed<>(failure, elapsedSince(start));
        }
        throw new AssertionError("Ожидалось исключение, но вызов завершился успешно");
    }

    /** Есть ли в цепочке причин исключение типа {@code type}. */
    public static boolean causedBy(Throwable failure, Class<? extends Throwable> type) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    private static Duration elapsedSince(long startNanos) {
        return Duration.ofNanos(System.nanoTime() - startNanos);
    }
}
