package com.example.lifecycle.practice.order;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Доступ к заказам из конспекта.
 *
 * <ul>
 *     <li>аннотация {@code @Repository} даёт proxy перевода ошибок на шаге 9.</li>
 * </ul>
 */
@Repository
public class OrderRepository {

    /**
     * Открытые заказы. Список учебный, без таблицы.
     *
     * @return открытые заказы
     */
    @Transactional(readOnly = true)
    public List<Order> findOpenOrders() {
        return List.of(new Order("order-1"));
    }
}
