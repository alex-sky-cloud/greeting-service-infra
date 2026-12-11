package com.example.vtcourse.t02;

import com.example.vtcourse.common.CallStats;
import com.example.vtcourse.common.Slow;

import java.util.Map;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Три независимые системы с данными клиента. Каждая отвечает со своей задержкой.
 *
 * <table>
 *   <tr><th>Метод</th><th>Задержка</th></tr>
 *   <tr><td>{@link #name(int)}</td><td>300 мс</td></tr>
 *   <tr><td>{@link #orderCount(int)}</td><td>200 мс</td></tr>
 *   <tr><td>{@link #bonusBalance(int)}</td><td>250 мс</td></tr>
 * </table>
 */
public class CustomerSystems {

    private static final long NAME_MILLIS = 300;

    private static final long ORDERS_MILLIS = 200;

    private static final long BONUSES_MILLIS = 250;

    private static final Map<Integer, String> NAMES = Map.of(
            1, "Анна Смирнова",
            2, "Борис Котов");

    private static final Map<Integer, Integer> ORDERS = Map.of(
            1, 4,
            2, 3);

    private static final Map<Integer, Integer> BONUSES = Map.of(
            1, 500,
            2, 0);

    private final CallStats stats = new CallStats();

    public String name(int customerId) throws InterruptedException {
        Slow.call(stats, NAME_MILLIS);
        return NAMES.get(customerId);
    }

    public int orderCount(int customerId) throws InterruptedException {
        Slow.call(stats, ORDERS_MILLIS);
        return ORDERS.get(customerId);
    }

    public int bonusBalance(int customerId) throws InterruptedException {
        Slow.call(stats, BONUSES_MILLIS);
        return BONUSES.get(customerId);
    }

    public CallStats stats() {
        return stats;
    }
}
