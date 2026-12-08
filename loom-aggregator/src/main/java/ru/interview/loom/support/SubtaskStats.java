package ru.interview.loom.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

import org.springframework.stereotype.Component;

/**
 * Счётчики исходов подзадач: сколько раз сервис ответил, упал или был отменён.
 *
 * <p>Тесты по счётчикам проверяют главное отличие scope от {@code Future}: при сбое
 * scope <b>отменяет</b> остальные подзадачи (растёт {@code cancelled}), а вариант на
 * {@code Future} дожидается их впустую (растёт {@code success}).</p>
 */
@Component
public class SubtaskStats {

    /**
     * Исход подзадачи.
     */
    public enum Outcome {
        /**
         * Подзадача вернула результат.
         */
        SUCCESS,
        /**
         * Подзадача упала с ошибкой внешнего сервиса.
         */
        FAILED,
        /**
         * Подзадачу прервали (interrupt): scope отменён или истёк таймаут.
         */
        CANCELLED
    }

    private final Map<String, LongAdder> counters = new ConcurrentHashMap<>();

    /**
     * Создаёт пустые счётчики; Spring вызывает конструктор сам.
     */
    public SubtaskStats() {
    }

    /**
     * Учитывает исход подзадачи.
     *
     * @param service имя сервиса, например {@code news:interfax}
     * @param outcome исход
     */
    public void record(String service, Outcome outcome) {
        counters.computeIfAbsent(
                        key(service, outcome), ignored -> new LongAdder()
                )
                .increment();
    }

    /**
     * Возвращает значение счётчика.
     *
     * @param service имя сервиса
     * @param outcome исход
     * @return сколько раз был такой исход
     */
    public long count(String service, Outcome outcome) {
        LongAdder counter = counters.get(key(service, outcome));
        return counter == null ? 0 : counter.sum();
    }

    /**
     * Строит ключ счётчика.
     *
     * @param service имя сервиса
     * @param outcome исход
     * @return ключ вида {@code news:interfax/CANCELLED}
     */
    private static String key(String service, Outcome outcome) {
        return service + "/" + outcome;
    }
}
