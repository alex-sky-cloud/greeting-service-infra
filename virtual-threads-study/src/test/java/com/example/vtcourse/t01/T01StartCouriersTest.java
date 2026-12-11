package com.example.vtcourse.t01;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 01.2. Условие: {@code docs/virtual-threads-course/01-model-tasks.md}. */
@DisplayName("Задача 01.2. Курьеры с именами")
class T01StartCouriersTest {

    private static final int COURIERS = 5;

    private static final Duration JOIN_TIMEOUT = Duration.ofSeconds(1);

    private static final String[] EXPECTED_NAMES = {"courier-1", "courier-2", "courier-3", "courier-4", "courier-5"};

    @Test
    @DisplayName("пять курьеров: courier-1 … courier-5, виртуальные, запущены, маршрут пройден пять раз")
    void namedVirtualCouriers() throws Exception {
        Set<String> routeThreadNames = ConcurrentHashMap.newKeySet();
        Runnable route = () -> routeThreadNames.add(Thread.currentThread().getName());

        List<Thread> couriers = new T01DispatchTasks(new SmsGateway()).startCouriers(COURIERS, route);

        for (Thread courier : couriers) {
            assertThat(courier.getState()).as("курьер запущен").isNotEqualTo(Thread.State.NEW);
            courier.join(JOIN_TIMEOUT);
        }

        assertThat(couriers).extracting(Thread::getName).containsExactly(EXPECTED_NAMES);
        assertThat(couriers).allMatch(Thread::isVirtual).allMatch(Thread::isDaemon);
        assertThat(routeThreadNames).containsExactlyInAnyOrder(EXPECTED_NAMES);
    }
}
