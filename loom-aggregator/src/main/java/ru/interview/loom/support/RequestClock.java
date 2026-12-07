package ru.interview.loom.support;

/**
 * Секундомер одного запроса: от него считается время в логах ({@code [+ 312 мс]}).
 *
 * @param startNanos момент старта по {@link System#nanoTime()}
 */
public record RequestClock(long startNanos) {

    /**
     * Запускает секундомер.
     *
     * @return секундомер, отсчитывающий время от текущего момента
     */
    public static RequestClock start() {
        return new RequestClock(System.nanoTime());
    }

    /**
     * Сколько прошло с момента старта.
     *
     * @return прошедшее время в миллисекундах
     */
    public long elapsedMs() {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
