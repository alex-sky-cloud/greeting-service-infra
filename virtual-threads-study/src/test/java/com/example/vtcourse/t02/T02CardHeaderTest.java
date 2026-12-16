package com.example.vtcourse.t02;

import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 02.2. Условие: {@code docs/virtual-threads-course/02-when-and-how-tasks.md}. */
@DisplayName("Задача 02.2. Шапка карточки клиента из трёх систем")
class T02CardHeaderTest {

    private static final int SYSTEMS = 3;

    private static final Duration TIME_LIMIT = Duration.ofMillis(450);

    @Test
    @DisplayName("клиент 1: строка из трёх систем быстрее 450 мс, вызовы на виртуальных потоках")
    void threeSystemsAtOnce() throws Exception {
        CustomerSystems systems = new CustomerSystems();

        Timed<String> result = Timing.measure(() -> new T02CardTasks(systems).cardHeader(1));

        assertThat(result.value()).isEqualTo("Анна Смирнова: заказов 4, бонусов 500");
        assertThat(result.took()).isLessThan(TIME_LIMIT);
        assertThat(systems.stats().calls()).isEqualTo(SYSTEMS);
        assertThat(systems.stats().maxInFlight()).isEqualTo(SYSTEMS);
        assertThat(systems.stats().threads()).allMatch(Thread::isVirtual);
    }

    @Test
    @DisplayName("клиент 2: нулевой баланс бонусов")
    void zeroBonuses() throws Exception {
        String header = new T02CardTasks(new CustomerSystems()).cardHeader(2);

        assertThat(header).isEqualTo("Борис Котов: заказов 3, бонусов 0");
    }
}

