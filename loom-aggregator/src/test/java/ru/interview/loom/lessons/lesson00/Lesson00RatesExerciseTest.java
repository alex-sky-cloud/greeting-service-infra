package ru.interview.loom.lessons.lesson00;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания 4 урока 00. Пока класс {@link DeliveryRates} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson00RatesExerciseTest {

    private static final int CALLERS = 50;

    private static final long FETCH_MILLIS = 300;

    @Test
    void fiftyCallersLoadRatesOnce() throws Exception {
        CountingRateClient client = new CountingRateClient(FETCH_MILLIS);
        DeliveryRates rates = new DeliveryRates(client);
        CyclicBarrier start = new CyclicBarrier(CALLERS);
        List<Thread> callers = new ArrayList<>();
        List<Integer> prices = new ArrayList<>();
        Object pricesLock = new Object();

        for (int number = 1; number <= CALLERS; number++) {
            Thread caller = Thread.ofPlatform().name("RateCaller-" + number).start(() -> {
                try {
                    start.await();
                    int price = rates.rate("standard");
                    synchronized (pricesLock) {
                        prices.add(price);
                    }
                } catch (Exception error) {
                    throw new RuntimeException(error);
                }
            });
            callers.add(caller);
        }
        for (Thread caller : callers) {
            caller.join();
        }

        assertThat(prices).hasSize(CALLERS).containsOnly(100);
        assertThat(client.fetchCount()).isEqualTo(1);
    }

    @Test
    void waitingCallerLeavesWhenInterrupted() throws Exception {
        CountDownLatch fetchStarted = new CountDownLatch(1);
        CountingRateClient client = new CountingRateClient(2_000, fetchStarted);
        DeliveryRates rates = new DeliveryRates(client);
        Thread loader = Thread.ofPlatform().name("RateLoader-1").start(() -> {
            try {
                rates.rate("standard");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        assertThat(fetchStarted.await(5, TimeUnit.SECONDS)).isTrue();

        List<Throwable> waiterErrors = java.util.Collections.synchronizedList(new ArrayList<>());
        Thread waiter = Thread.ofPlatform().name("RateCaller-2").unstarted(() -> {
            try {
                rates.rate("express");
            } catch (Throwable error) {
                waiterErrors.add(error);
            }
        });
        waiter.start();
        waitUntilBlocked(waiter);
        Instant started = Instant.now();
        waiter.interrupt();
        waiter.join(1_000);
        loader.interrupt();
        loader.join(3_000);

        assertThat(waiter.isAlive()).isFalse();
        assertThat(waiterErrors).singleElement().isInstanceOf(InterruptedException.class);
        assertThat(Duration.between(started, Instant.now()).toMillis()).isLessThan(1_000);
    }

    @Test
    void afterLoadNextCallDoesNotWaitForFetch() throws Exception {
        CountingRateClient client = new CountingRateClient(FETCH_MILLIS);
        DeliveryRates rates = new DeliveryRates(client);
        rates.rate("standard");
        Instant started = Instant.now();
        int price = rates.rate("express");
        long elapsedMillis = Duration.between(started, Instant.now()).toMillis();

        assertThat(price).isEqualTo(250);
        assertThat(client.fetchCount()).isEqualTo(1);
        assertThat(elapsedMillis).isLessThan(FETCH_MILLIS);
    }

    private static void waitUntilBlocked(Thread thread) throws InterruptedException {
        Instant deadline = Instant.now().plusSeconds(5);
        while (thread.getState() != Thread.State.WAITING && thread.getState() != Thread.State.TIMED_WAITING) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError("поток " + thread.getName() + " не встал в ожидание, состояние " + thread.getState());
            }
            Thread.sleep(10);
        }
    }

    private static final class CountingRateClient implements RateClient {

        private final long fetchMillis;

        private final CountDownLatch started;

        private final AtomicInteger fetches = new AtomicInteger();

        private CountingRateClient(long fetchMillis) {
            this(fetchMillis, new CountDownLatch(0));
        }

        private CountingRateClient(long fetchMillis, CountDownLatch started) {
            this.fetchMillis = fetchMillis;
            this.started = started;
        }

        @Override
        public Map<String, Integer> fetchRates() {
            fetches.incrementAndGet();
            started.countDown();
            try {
                Thread.sleep(fetchMillis);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            return Map.of("standard", 100, "express", 250);
        }

        private int fetchCount() {
            return fetches.get();
        }
    }
}
