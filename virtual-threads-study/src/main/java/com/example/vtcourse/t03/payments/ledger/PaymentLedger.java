package com.example.vtcourse.t03.payments.ledger;

import com.example.vtcourse.common.CallStats;
import com.example.vtcourse.common.Slow;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Таблица операций в базе данных. Запись одной операции списания блокирует поток на 100 мс.
 * Счётчики ведутся отдельно по каждому IBAN и по всей таблице.
 */
public class PaymentLedger {

    private static final long WRITE_MILLIS = 100;

    private final CallStats overall = new CallStats();

    private final Map<String, CallStats> byIban = new ConcurrentHashMap<>();

    private final List<String> records = new CopyOnWriteArrayList<>();

    public void record(String iban, long amount) throws InterruptedException {
        CallStats ibanStats = statsFor(iban);
        ibanStats.enter();
        try {
            Slow.call(overall, WRITE_MILLIS);
        } finally {
            ibanStats.exit();
        }
        StringBuilder line = new StringBuilder();
        line.append(iban);
        line.append(": -");
        line.append(amount);
        records.add(line.toString());
    }

    /** Записанные операции в порядке записи, например {@code "RU-1: -100"}. */
    public List<String> records() {
        return List.copyOf(records);
    }

    /** Счётчики записей по одному счёту. */
    public CallStats statsFor(String iban) {
        CallStats existing = byIban.get(iban);
        if (existing != null) {
            return existing;
        }
        CallStats created = new CallStats();
        CallStats raced = byIban.putIfAbsent(iban, created);
        if (raced == null) {
            return created;
        }
        return raced;
    }

    /** Счётчики записей по всей таблице. */
    public CallStats overall() {
        return overall;
    }
}
