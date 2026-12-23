package ru.interview.loom.lessons.lesson00;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания 3 урока 00. Пока класс {@link ReceiptPrinter} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson00PrinterExerciseTest {

    private static final long PRINT_MILLIS = 200;

    @Test
    void secondCallReturnsFalseWhilePrinterIsBusy() throws InterruptedException {
        ReceiptPrinter printer = new ReceiptPrinter();
        Thread first = Thread.ofPlatform().name("Cashier-1").start(() -> printQuietly(printer, "чек-1"));
        Thread.sleep(50);

        Instant started = Instant.now();
        boolean secondPrinted = printer.print("чек-2");
        long waitedMillis = Duration.between(started, Instant.now()).toMillis();
        first.join();

        assertThat(secondPrinted).isFalse();
        assertThat(waitedMillis).isLessThan(PRINT_MILLIS);
        assertThat(printer.lastPrinted()).isEqualTo("чек-1");
        assertThat(printer.print("чек-3")).isTrue();
        assertThat(printer.lastPrinted()).isEqualTo("чек-3");
    }

    @Test
    void freePrinterPrints() throws InterruptedException {
        ReceiptPrinter printer = new ReceiptPrinter();

        assertThat(printer.print("чек-1")).isTrue();
        assertThat(printer.lastPrinted()).isEqualTo("чек-1");
    }

    private static void printQuietly(ReceiptPrinter printer, String receipt) {
        try {
            printer.print(receipt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
