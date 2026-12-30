package com.example.lifecycle.demo;

/**
 * Отчёт, который нужно напечатать после старта контекста.
 *
 * <p>Интерфейс один, реализаций несколько. Контейнер собирает все bean этого типа
 * в {@code List<StartupReport>} и передаёт список в {@link ConcurrentAccountRequests}.
 * Какая реализация за какой ключ отвечает, говорит {@link #getKey()}, а не имя bean.</p>
 *
 * <p>Чтобы добавить новый тип отчёта, этот интерфейс не меняйте.</p>
 *
 * <ol>
 *     <li>добавьте константу в {@link StartupReportKey};</li>
 *     <li>добавьте ту же константу в {@code lifecycle.startup.reports} в {@code application.yml};</li>
 *     <li>создайте новый класс с этим интерфейсом и верните новую константу из {@code getKey()}.</li>
 * </ol>
 */
public interface StartupReport {

    /**
     * Ключ этого отчёта.
     *
     * <p>Новый тип — новая константа {@link StartupReportKey} и новый класс, не правка существующих реализаций.</p>
     *
     * @return константа enum, та же, что в {@code application.yml}
     */
    StartupReportKey getKey();

    /**
     * Печатает свой блок в консоль.
     */
    void print();
}
