package com.example.vtcourse.t01;

import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 01.1. Условие: {@code docs/virtual-threads-course/01-model-tasks.md}. */
@DisplayName("Задача 01.1. Рассылка SMS")
class T01SendAllTest {

    private static final int ACCEPTED_PHONES = 990;

    private static final int REJECTED_PHONES = 10;

    private static final int ALL_PHONES = ACCEPTED_PHONES + REJECTED_PHONES;

    private static final Duration TIME_LIMIT = Duration.ofMillis(1500);

    @Test
    @DisplayName("1000 номеров: 990 принято, все отправки одновременно, каждая на своём виртуальном потоке")
    void sendsAllConcurrently() throws Exception {
        SmsGateway gateway = new SmsGateway();
        List<String> phones = phones();

        Timed<Integer> result = Timing.measure(() -> new T01DispatchTasks(gateway).sendAll(phones));

        assertThat(result.value()).isEqualTo(ACCEPTED_PHONES);
        assertThat(gateway.stats().calls()).as("вызовов шлюза к моменту возврата").isEqualTo(ALL_PHONES);
        assertThat(gateway.stats().inFlight()).as("отправок ещё в работе после возврата").isZero();
        assertThat(result.took()).isLessThan(TIME_LIMIT);
        assertThat(gateway.stats().threads()).allMatch(Thread::isVirtual);
        assertThat(Set.copyOf(gateway.stats().threads())).as("разных потоков").hasSize(ALL_PHONES);
    }

    private static List<String> phones() {
        List<String> phones = new ArrayList<>();
        for (int number = 0; number < ACCEPTED_PHONES; number++) {
            phones.add("+7900" + String.format("%07d", number));
        }

        for (int number = 0; number < REJECTED_PHONES; number++) {
            phones.add("8900" + String.format("%07d", number));
        }
        return phones;
    }
}
