package com.example.vtcourse.t03.tariffs.service;

import com.example.vtcourse.t03.tariffs.client.TariffClient;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Тема 03. Практика: задача 2.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/03-locks-pinning-tasks.md}.
 */
public class T03TariffService {

    private final TariffClient client;

    private final ReentrantLock lock = new ReentrantLock();

    volatile private Map<String, Integer> stringIntegerMap = new ConcurrentHashMap<>();

    public T03TariffService(TariffClient client) {
        this.client = client;
    }

    /**
     * Задача 2. Цена доставки по плану; тарифы загружаются по сети один раз.
     */
    public int rate(String plan) throws InterruptedException {
        lock.lock();
        try {
            if (stringIntegerMap.isEmpty()) {
                stringIntegerMap = client.fetchRates();
            }
        } finally {
            lock.unlock();
        }
        return stringIntegerMap.get(plan);
    }
}
