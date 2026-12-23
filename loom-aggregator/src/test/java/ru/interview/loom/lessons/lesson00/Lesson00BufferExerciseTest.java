package ru.interview.loom.lessons.lesson00;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания 5 урока 00. Пока класс {@link OrderBuffer} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson00BufferExerciseTest {

    private static final int CAPACITY = 2;

    @Test
    void takeWaitsUntilPutAddsOrder() throws InterruptedException {
        OrderBuffer buffer = new OrderBuffer(CAPACITY);
        List<String> taken = new ArrayList<>();
        Thread packer = Thread.ofPlatform().name("Packer-1").start(() -> takeQuietly(buffer, taken));
        waitUntilBlocked(packer);

        buffer.put("order-1");
        packer.join(1_000);

        assertThat(taken).containsExactly("order-1");
        assertThat(buffer.size()).isZero();
    }

    @Test
    void putWaitsWhenBufferIsFull() throws InterruptedException {
        OrderBuffer buffer = new OrderBuffer(CAPACITY);
        buffer.put("order-1");
        buffer.put("order-2");

        Thread checkout = Thread.ofPlatform().name("Checkout-5").start(() -> putQuietly(buffer, "order-3"));
        waitUntilBlocked(checkout);
        assertThat(buffer.size()).isEqualTo(CAPACITY);

        String first = buffer.take();
        checkout.join(1_000);

        assertThat(first).isEqualTo("order-1");
        assertThat(buffer.size()).isEqualTo(CAPACITY);
        assertThat(checkout.isAlive()).isFalse();
        assertThat(buffer.take()).isEqualTo("order-2");
        assertThat(buffer.take()).isEqualTo("order-3");
        assertThat(buffer.size()).isZero();
    }

    @Test
    void waitingTakeLeavesWhenInterrupted() throws InterruptedException {
        OrderBuffer buffer = new OrderBuffer(CAPACITY);
        List<Throwable> errors = java.util.Collections.synchronizedList(new ArrayList<>());
        Thread packer = Thread.ofPlatform().name("Packer-1").unstarted(() -> {
            try {
                buffer.take();
            } catch (Throwable error) {
                errors.add(error);
            }
        });
        packer.start();
        waitUntilBlocked(packer);
        Instant started = Instant.now();
        packer.interrupt();
        packer.join(1_000);

        assertThat(packer.isAlive()).isFalse();
        assertThat(errors).singleElement().isInstanceOf(InterruptedException.class);
        assertThat(Duration.between(started, Instant.now()).toMillis()).isLessThan(1_000);
        assertThat(buffer.size()).isZero();
    }

    @Test
    void twoPackersAndFiveCheckoutsDeliverAllOrders() throws InterruptedException {
        OrderBuffer buffer = new OrderBuffer(CAPACITY);
        List<String> packed = new ArrayList<>();
        Object packedLock = new Object();
        List<Thread> packers = new ArrayList<>();
        for (int number = 1; number <= 2; number++) {
            Thread packer = Thread.ofPlatform().name("Packer-" + number).start(() -> {
                try {
                    while (true) {
                        String orderId = buffer.take();
                        synchronized (packedLock) {
                            packed.add(orderId);
                        }
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            packers.add(packer);
        }

        List<Thread> checkouts = new ArrayList<>();
        for (int number = 1; number <= 5; number++) {
            String orderId = "order-" + number;
            Thread checkout = Thread.ofPlatform().name("Checkout-" + number).start(() -> putQuietly(buffer, orderId));
            checkouts.add(checkout);
        }
        for (Thread checkout : checkouts) {
            checkout.join();
        }

        Instant deadline = Instant.now().plusSeconds(5);
        while (packed.size() < 5 && Instant.now().isBefore(deadline)) {
            Thread.sleep(10);
        }
        for (Thread packer : packers) {
            packer.interrupt();
            packer.join();
        }

        assertThat(packed).containsExactlyInAnyOrder("order-1", "order-2", "order-3", "order-4", "order-5");
        assertThat(buffer.size()).isZero();
    }

    private static void putQuietly(OrderBuffer buffer, String orderId) {
        try {
            buffer.put(orderId);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static void takeQuietly(OrderBuffer buffer, List<String> taken) {
        try {
            taken.add(buffer.take());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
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
}
