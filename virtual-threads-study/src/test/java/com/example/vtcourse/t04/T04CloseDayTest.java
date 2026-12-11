package com.example.vtcourse.t04;

import com.example.vtcourse.common.RequestContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 04.2. Условие: {@code docs/virtual-threads-course/04-scoped-values-tasks.md}. */
@DisplayName("Задача 04.2. Закрытие дня со служебным шагом")
class T04CloseDayTest {

    @Test
    @DisplayName("отчёт и выход — от пользователя, резервная копия — от system")
    void systemStep() throws Exception {
        AuditLog audit = new AuditLog();

        new T04RequestTasks(new OrderService(audit)).closeDay("vera");

        assertThat(audit.lines()).containsExactly("vera: отчёт за день", "system: резервная копия", "vera: выход");
        assertThat(RequestContext.USER.isBound()).isFalse();
    }
}
