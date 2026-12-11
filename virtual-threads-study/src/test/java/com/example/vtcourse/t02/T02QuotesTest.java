package com.example.vtcourse.t02;

import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 02.1. Условие: {@code docs/virtual-threads-course/02-when-and-how-tasks.md}. */
@DisplayName("Задача 02.1. Тарифы партнёра, не больше трёх запросов одновременно")
class T02QuotesTest {

    private static final List<String> CITIES = List.of(
            "Москва", "Казань", "Самара", "Пермь", "Уфа", "Омск",
            "Томск", "Тула", "Псков", "Сочи", "Курск", "Иркутск");

    private static final int PARTNER_LIMIT = 3;

    private static final Duration FASTEST = Duration.ofMillis(380);

    private static final Duration SLOWEST = Duration.ofMillis(800);

    @Test
    @DisplayName("12 городов: все цены, одновременно ровно 3 запроса, каждый запрос — свой виртуальный поток")
    void limitedByThree() throws Exception {
        TariffService service = new TariffService();

        Timed<Map<String, Integer>> result = Timing.measure(() -> new T02TariffTasks(service).quotes(CITIES));

        assertThat(result.value()).containsExactlyInAnyOrderEntriesOf(TariffService.PRICES);
        assertThat(service.stats().calls()).isEqualTo(CITIES.size());
        assertThat(service.stats().maxInFlight()).as("запросов одновременно").isEqualTo(PARTNER_LIMIT);
        assertThat(result.took()).isBetween(FASTEST, SLOWEST);
        assertThat(service.stats().threads()).allMatch(Thread::isVirtual);
        assertThat(Set.copyOf(service.stats().threads())).as("разных потоков").hasSize(CITIES.size());
    }
}
