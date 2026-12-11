package com.example.vtcourse.t05;

import com.example.vtcourse.common.RequestContext;
import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 05.1. Условие: {@code docs/virtual-threads-course/05-structured-concurrency-tasks.md}. */
@DisplayName("Задача 05.1. Карточка клиента: всё или ничего")
class T05CardTest {

    private static final Duration SUCCESS_LIMIT = Duration.ofMillis(450);

    private static final Duration FAILURE_LIMIT = Duration.ofMillis(200);

    @Test
    @DisplayName("клиент 1: строка быстрее 450 мс, оба вызова от имени anna на виртуальных потоках")
    void success() throws Exception {
        CustomerClients clients = new CustomerClients();
        T05StructuredTasks tasks = new T05StructuredTasks(clients);

        Timed<String> result = Timing.measure(() -> ScopedValue.where(RequestContext.USER, "anna").call(() -> tasks.card(1)));

        assertThat(result.value()).isEqualTo("Анна Смирнова: заказов 4");
        assertThat(result.took()).isLessThan(SUCCESS_LIMIT);
        assertThat(clients.seenUsers()).containsExactly("anna", "anna");
        assertThat(clients.stats().threads()).hasSize(2).allMatch(Thread::isVirtual);
    }

    @Test
    @DisplayName("клиент 13: ошибка заказов за 200 мс, профиль прерван, после ответа ничего не работает")
    void failureCancelsSibling() {
        CustomerClients clients = new CustomerClients();
        T05StructuredTasks tasks = new T05StructuredTasks(clients);

        Timed<Throwable> failure = Timing.measureFailure(() -> tasks.card(CustomerClients.BROKEN_CUSTOMER));

        assertThat(Timing.causedBy(failure.value(), OrdersUnavailableException.class))
                .as("в причинах — OrdersUnavailableException, а не %s", failure.value())
                .isTrue();
        assertThat(failure.took()).isLessThan(FAILURE_LIMIT);
        assertThat(clients.stats().interruptedCount()).as("прерванных вызовов профиля").isEqualTo(1);
        assertThat(clients.stats().inFlight()).as("вызовов в работе после ответа").isZero();
    }
}
