package ru.interview.loom.support;

import org.slf4j.Logger;

/**
 * Логирование с именем потока, признаком {@code virtual} и потоком-носителем.
 *
 * <p>Нужно, чтобы при запуске было видно:</p>
 * <ul>
 *   <li>в каком потоке работает код: обработчик Tomcat ({@code tomcat-handler-N}),
 *   подзадача scope ({@code report-N}, {@code news-N}) или пул {@code Future};</li>
 *   <li>что поток виртуальный ({@code virtual=true});</li>
 *   <li>на каком потоке-носителе (carrier) он сейчас выполняется:
 *   {@code ForkJoinPool-1-worker-N}. После блокировки носитель может смениться.</li>
 * </ul>
 */
public final class ThreadLog {

    /**
     * Утилитный класс: экземпляры не нужны.
     */
    private ThreadLog() {
    }

    /**
     * Описывает текущий поток.
     *
     * <p>Для виртуального потока {@code Thread.toString()} имеет вид
     * {@code VirtualThread[#52,report-0]/runnable@ForkJoinPool-1-worker-3}: часть после
     * {@code @} — поток-носитель, на котором виртуальный поток смонтирован прямо сейчас.</p>
     *
     * @return строка вида {@code report-0 virtual=true carrier=ForkJoinPool-1-worker-3}
     */
    public static String describe() {
        Thread current = Thread.currentThread();
        String name = current.getName().isEmpty() ? "#" + current.threadId() : current.getName();
        String text = current.toString();
        // У платформенного потока носителя нет: он сам и есть поток ОС
        String carrier = current.isVirtual() && text.contains("@")
                ? text.substring(text.indexOf('@') + 1)
                : "-";
        return name + " virtual=" + current.isVirtual() + " carrier=" + carrier;
    }

    /**
     * Пишет сообщение уровня INFO со временем от начала запроса и описанием потока.
     *
     * @param log     логгер класса
     * @param clock   секундомер запроса
     * @param message текст
     */
    public static void info(Logger log, RequestClock clock, String message) {
        log.info("[+{} мс] [{}] {}", String.format("%5d", clock.elapsedMs()), describe(), message);
    }

    /**
     * Пишет сообщение уровня WARN со временем от начала запроса и описанием потока.
     *
     * @param log     логгер класса
     * @param clock   секундомер запроса
     * @param message текст
     */
    public static void warn(Logger log, RequestClock clock, String message) {
        log.warn("[+{} мс] [{}] {}", String.format("%5d", clock.elapsedMs()), describe(), message);
    }
}
