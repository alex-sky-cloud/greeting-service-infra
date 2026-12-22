package com.example.vtcourse.t03.tariffs;

import com.example.vtcourse.t03.tariffs.client.TariffClient;
import com.example.vtcourse.t03.tariffs.service.T03TariffService;

import com.example.vtcourse.common.PinnedEvents;
import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import jdk.jfr.consumer.RecordedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 03.2. Условие: {@code docs/virtual-threads-course/03-locks-pinning-tasks.md}. */
@DisplayName("Задача 03.2. Тарифы без static-блока")
class T03TariffTest {

    private static final int FIRST_CHECKOUTS = 50;

    private static final int STANDARD_RATE = 100;

    private static final int PREMIUM_RATE = 250;

    private static final Duration CACHED_SLOWEST = Duration.ofMillis(50);

    @Test
    @DisplayName("50 первых заказов сразу: тарифы загружены один раз, все получили 100, носители не закреплены")
    void firstCheckouts() throws Exception {
        TariffClient client = new TariffClient();
        T03TariffService service = new T03TariffService(client);
        List<Future<Integer>> answers = new ArrayList<>();

        List<RecordedEvent> pinned = PinnedEvents.during(() -> {
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int number = 1; number <= FIRST_CHECKOUTS; number++) {
                    answers.add(executor.submit(() -> service.rate("standard")));
                }
            }
        });

        for (Future<Integer> answer : answers) {
            assertThat(answer.get()).isEqualTo(STANDARD_RATE);
        }
        assertThat(client.stats().calls()).as("запросов тарифов по сети").isEqualTo(1);
        assertThat(pinned).as("событий jdk.VirtualThreadPinned").isEmpty();
    }

    @Test
    @DisplayName("после загрузки тарифы берутся из памяти, у нового сервиса свои тарифы")
    void loadedOncePerService() throws Exception {
        TariffClient client = new TariffClient();
        T03TariffService service = new T03TariffService(client);

        assertThat(service.rate("standard")).isEqualTo(STANDARD_RATE);
        Timed<Integer> premium = Timing.measure(() -> service.rate("premium"));

        assertThat(premium.value()).isEqualTo(PREMIUM_RATE);
        assertThat(premium.took()).as("время второго вызова").isLessThan(CACHED_SLOWEST);
        assertThat(client.stats().calls()).as("запросов тарифов по сети").isEqualTo(1);
    }
}
