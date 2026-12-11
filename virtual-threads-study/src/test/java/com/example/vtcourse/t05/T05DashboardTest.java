package com.example.vtcourse.t05;

import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 05.3. Условие: {@code docs/virtual-threads-course/05-structured-concurrency-tasks.md}. */
@DisplayName("Задача 05.3. Панель оператора за 300 мс")
class T05DashboardTest {

    private static final Duration DEADLINE_FASTEST = Duration.ofMillis(280);

    private static final Duration DEADLINE_SLOWEST = Duration.ofMillis(450);

    private static final Duration ALL_IN_TIME_LIMIT = Duration.ofMillis(270);

    @Test
    @DisplayName("медленный виджет — прочерк и прерван, порядок как в списке, ответ быстрее 450 мс")
    void slowWidgetDashed() throws Exception {
        Widget orders = new Widget("заказы", 100, "12");
        Widget weather = new Widget("погода", 2000, "+5");
        Widget bonuses = new Widget("бонусы", 200, "500");
        T05StructuredTasks tasks = new T05StructuredTasks(new CustomerClients());

        Timed<List<String>> result = Timing.measure(() -> tasks.dashboard(List.of(orders, weather, bonuses)));

        assertThat(result.value()).containsExactly("заказы: 12", "погода: —", "бонусы: 500");
        assertThat(result.took()).isBetween(DEADLINE_FASTEST, DEADLINE_SLOWEST);
        assertThat(weather.stats().interruptedCount()).as("медленный виджет прерван").isEqualTo(1);
        assertThat(weather.stats().inFlight()).isZero();
    }

    @Test
    @DisplayName("все виджеты успели — все значения, ответ без ожидания срока")
    void allInTime() throws Exception {
        List<Widget> widgets = List.of(
                new Widget("заказы", 150, "12"),
                new Widget("бонусы", 50, "500"));
        T05StructuredTasks tasks = new T05StructuredTasks(new CustomerClients());

        Timed<List<String>> result = Timing.measure(() -> tasks.dashboard(widgets));

        assertThat(result.value()).containsExactly("заказы: 12", "бонусы: 500");
        assertThat(result.took()).isLessThan(ALL_IN_TIME_LIMIT);
    }
}
