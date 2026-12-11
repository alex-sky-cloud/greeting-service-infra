package com.example.vtcourse.t04;

import com.example.vtcourse.common.RequestContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 04.1. Условие: {@code docs/virtual-threads-course/04-scoped-values-tasks.md}. */
@DisplayName("Задача 04.1. Действия пользователя в аудите")
class T04HandleTest {

    @Test
    @DisplayName("все действия — от имени anna; после запроса пользователь не привязан")
    void actionsAsUser() throws Exception {
        AuditLog audit = new AuditLog();
        OrderService orders = new OrderService(audit);

        new T04RequestTasks(orders).handle("anna", List.of("оплата", "отгрузка"));
        orders.perform("ночная сверка");

        assertThat(audit.lines()).containsExactly("anna: оплата", "anna: отгрузка", "anonymous: ночная сверка");
        assertThat(RequestContext.USER.isBound()).isFalse();
    }

    @Test
    @DisplayName("два запроса одновременно не путают пользователей")
    void parallelRequests() throws Exception {
        AuditLog audit = new AuditLog();
        T04RequestTasks tasks = new T04RequestTasks(new OrderService(audit));

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> anna = executor.submit(() -> handle(tasks, "anna", List.of("a1", "a2", "a3")));
            Future<?> boris = executor.submit(() -> handle(tasks, "boris", List.of("b1", "b2", "b3")));
            anna.get();
            boris.get();
        }

        assertThat(audit.lines()).containsExactlyInAnyOrder(
                "anna: a1", "anna: a2", "anna: a3", "boris: b1", "boris: b2", "boris: b3");
    }

    private static Void handle(T04RequestTasks tasks, String user, List<String> actions) throws Exception {
        tasks.handle(user, actions);
        return null;
    }
}
