package com.example.vtcourse.t03.confirmation.journal;

import com.example.vtcourse.common.CallStats;
import com.example.vtcourse.common.Slow;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Журнал подтверждённых заказов в файле. Запись строки блокирует поток на 5 мс.
 * Строки хранятся в порядке записи.
 */
public class OrderJournal {

    private static final long APPEND_MILLIS = 5;

    private final CallStats stats = new CallStats();

    private final List<String> lines = new CopyOnWriteArrayList<>();

    public void append(String line) throws InterruptedException {
        Slow.call(stats, APPEND_MILLIS);
        lines.add(line);
    }

    /** Строки журнала в порядке записи. */
    public List<String> lines() {
        return List.copyOf(lines);
    }

    public CallStats stats() {
        return stats;
    }
}
