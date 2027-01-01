package com.example.lifecycle.demo;

/**
 * Отчёт, который нужно напечатать после старта контекста.
 *
 * <ul>
 *     <li>интерфейс один, реализаций несколько;</li>
 *     <li>контейнер собирает все bean этого типа в {@code List<StartupReport>} и передаёт список в {@link ConcurrentAccountRequests};</li>
 *     <li>какая реализация за какой ключ отвечает, говорит метод {@link #getKey()}, а не имя bean;</li>
 *     <li>чтобы добавить новый тип отчёта, этот интерфейс не меняйте.</li>
 * </ul>
 *
 * <ol>
 *     <li>добавьте константу в {@link StartupReportKey};</li>
 *     <li>добавьте ту же константу в {@code lifecycle.startup.reports} в {@code application.yml};</li>
 *     <li>создайте новый класс с этим интерфейсом и верните новую константу из {@code StartupReport.getKey()}.</li>
 * </ol>
 */
public interface StartupReport {

    /**
     * Ключ этого отчёта.
     *
     * <ul>
     *     <li>новый тип — новая константа {@link StartupReportKey} и новый класс, не правка существующих реализаций.</li>
     * </ul>
     *
     * @return константа enum, та же, что в {@code application.yml}
     */
    StartupReportKey getKey();

    /**
     * Печатает свой блок в консоль.
     */
    void print();
}
