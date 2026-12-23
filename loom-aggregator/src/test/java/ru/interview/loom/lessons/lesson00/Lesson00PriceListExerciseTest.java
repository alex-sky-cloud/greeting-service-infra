package ru.interview.loom.lessons.lesson00;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания 2 урока 00. Пока класс {@link PriceList} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson00PriceListExerciseTest {

    private static final int WRITERS = 8;

    private static final int PRICES_PER_WRITER = 200;

    @Test
    void sumCallsPriceOfUnderTheSameLock() {
        PriceList prices = new PriceList();
        prices.put("box-1", 10);
        prices.put("box-2", 25);
        prices.put("box-3", 40);

        int total = prices.sum(List.of("box-1", "box-2", "box-3"));

        assertThat(total).isEqualTo(75);
        assertThat(prices.priceOf("box-2")).isEqualTo(25);
    }

    @Test
    void concurrentPutsDoNotLosePrices() throws InterruptedException {
        PriceList prices = new PriceList();
        List<Thread> writers = new ArrayList<>();
        for (int writer = 1; writer <= WRITERS; writer++) {
            int writerNumber = writer;
            Thread thread = Thread.ofPlatform().name("PriceWriter-" + writerNumber).start(() -> {
                for (int item = 1; item <= PRICES_PER_WRITER; item++) {
                    String sku = "w" + writerNumber + "-box-" + item;
                    prices.put(sku, item);
                }
            });
            writers.add(thread);
        }
        for (Thread writer : writers) {
            writer.join();
        }

        int expectedSum = WRITERS * PRICES_PER_WRITER * (PRICES_PER_WRITER + 1) / 2;
        List<String> allSkus = new ArrayList<>();
        for (int writer = 1; writer <= WRITERS; writer++) {
            for (int item = 1; item <= PRICES_PER_WRITER; item++) {
                allSkus.add("w" + writer + "-box-" + item);
            }
        }

        assertThat(prices.sum(allSkus)).isEqualTo(expectedSum);
    }
}
