package ru.interview.loom.reentrantlock.condition;

/**
 * Печатает время от старта примера, имя потока и сообщение.
 */
public final class PackingLog {

    private static final long START_NANOS = System.nanoTime();

    private static final long NANOS_IN_MILLI = 1_000_000;

    private PackingLog() {
    }

    public static void log(String text) {
        /** Миллисекунды от старта примера. */
        long elapsedMillis = (System.nanoTime() - START_NANOS) / NANOS_IN_MILLI;

        System.out.printf("[%4d мс] %-10s | %s%n", elapsedMillis, Thread.currentThread().getName(), text);
    }
}
