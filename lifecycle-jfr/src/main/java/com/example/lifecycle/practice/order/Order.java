package com.example.lifecycle.practice.order;

/**
 * Заказ из конспекта шага 4.
 */
public class Order {

    private final String id;

    /**
     * @param id номер заказа
     */
    public Order(String id) {
        this.id = id;
    }

    /**
     * @return номер заказа
     */
    public String getId() {
        return id;
    }
}
