package com.example.vtcourse.t03;

import com.example.vtcourse.common.PinnedEvents;
import jdk.jfr.consumer.RecordedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 03.1. Условие: {@code docs/virtual-threads-course/03-locks-pinning-tasks.md}. */
@DisplayName("Задача 03.1. Последние единицы товара")
class T03ReserveTest {

    private static final int STOCK = 30;

    private static final int ORDERS = 100;

    private static final String REMAINDER_SEPARATOR = ": ";

    @Test
    @DisplayName("100 заказов на 30 единиц: 30 резервов, журнал по убыванию остатка, без закрепления носителей")
    void exactlyThirty() throws Exception {
        ReservationLog log = new ReservationLog();
        T03Warehouse warehouse = new T03Warehouse(STOCK, log);
        List<Future<Boolean>> answers = new ArrayList<>();

        List<RecordedEvent> pinned = PinnedEvents.during(() -> reserveConcurrently(warehouse, answers));

        assertThat(countReserved(answers)).isEqualTo(STOCK);
        assertThat(warehouse.remaining()).isZero();
        assertThat(log.lines()).hasSize(STOCK);
        assertThat(remaindersFrom(log)).as("остаток в журнале строго по убыванию").containsExactlyElementsOf(expectedRemainders());
        assertThat(log.stats().maxInFlight()).as("записей в журнал одновременно").isEqualTo(1);
        assertThat(pinned).as("событий jdk.VirtualThreadPinned").isEmpty();
    }

    private static void reserveConcurrently(T03Warehouse warehouse, List<Future<Boolean>> answers) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int number = 1; number <= ORDERS; number++) {
                String orderId = "order-" + number;
                answers.add(executor.submit(() -> warehouse.reserve(orderId)));
            }
        }
    }

    private static int countReserved(List<Future<Boolean>> answers) throws Exception {
        int reserved = 0;
        for (Future<Boolean> answer : answers) {
            if (answer.get()) {
                reserved++;
            }
        }
        return reserved;
    }

    private static List<String> remaindersFrom(ReservationLog log) {
        List<String> remainders = new ArrayList<>();
        for (String line : log.lines()) {
            int separator = line.indexOf(REMAINDER_SEPARATOR);
            remainders.add(line.substring(separator + REMAINDER_SEPARATOR.length()));
        }
        return remainders;
    }

    private static List<String> expectedRemainders() {
        List<String> remainders = new ArrayList<>();
        for (int left = STOCK - 1; left >= 0; left--) {
            remainders.add("осталось " + left);
        }
        return remainders;
    }
}
