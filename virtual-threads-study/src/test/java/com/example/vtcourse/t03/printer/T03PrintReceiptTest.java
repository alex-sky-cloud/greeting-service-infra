package com.example.vtcourse.t03.printer;

import com.example.vtcourse.t03.printer.domain.ReceiptPrinter;
import com.example.vtcourse.t03.printer.service.T03PrinterTasks;

import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 03.3. Условие: {@code docs/virtual-threads-course/03-locks-pinning-tasks.md}. */
@DisplayName("Задача 03.3. Единственный принтер чеков")
class T03PrintReceiptTest {

    private static final long SECOND_RECEIPT_DELAY_MILLIS = 30;

    private static final Duration REFUSAL_FASTEST = Duration.ofMillis(90);

    private static final Duration REFUSAL_SLOWEST = Duration.ofMillis(250);

    private static final int CASH_DESKS = 5;

    @Test
    @DisplayName("второй чек ждёт не дольше 100 мс и получает отказ, следующий печатается")
    void busyPrinter() throws Exception {
        ReceiptPrinter printer = new ReceiptPrinter();
        T03PrinterTasks tasks = new T03PrinterTasks(printer);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> first = executor.submit(() -> tasks.printReceipt("A-1"));
            Thread.sleep(SECOND_RECEIPT_DELAY_MILLIS);

            Timed<String> second = Timing.measure(() -> tasks.printReceipt("A-2"));

            assertThat(second.value()).isEqualTo("принтер занят: A-2");
            assertThat(second.took()).isBetween(REFUSAL_FASTEST, REFUSAL_SLOWEST);
            assertThat(first.get()).isEqualTo("напечатан: A-1");
        }

        assertThat(tasks.printReceipt("A-3")).isEqualTo("напечатан: A-3");
        assertThat(printer.printed()).containsExactly("A-1", "A-3");
        assertThat(printer.stats().maxInFlight()).as("печатей одновременно").isEqualTo(1);
    }

    @Test
    @DisplayName("пять касс сразу: печатает одна, остальные получают отказ, принтер не портит чеки")
    void fiveAtOnce() throws Exception {
        ReceiptPrinter printer = new ReceiptPrinter();
        T03PrinterTasks tasks = new T03PrinterTasks(printer);
        List<Future<String>> answers = new ArrayList<>();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int desk = 1; desk <= CASH_DESKS; desk++) {
                String receiptId = "B-" + desk;
                answers.add(executor.submit(() -> tasks.printReceipt(receiptId)));
            }
        }

        List<String> texts = new ArrayList<>();
        for (Future<String> answer : answers) {
            texts.add(answer.get());
        }

        assertThat(texts).filteredOn(text -> text.startsWith("напечатан")).hasSize(1);
        assertThat(texts).filteredOn(text -> text.startsWith("принтер занят")).hasSize(CASH_DESKS - 1);
        assertThat(printer.stats().maxInFlight()).isEqualTo(1);
    }

    @Test
    @DisplayName("принтер зажевал бумагу: касса получает ошибку, следующий чек печатается")
    void paperJam() throws Exception {
        ReceiptPrinter printer = new ReceiptPrinter();
        T03PrinterTasks tasks = new T03PrinterTasks(printer);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> jammed = executor.submit(() -> tasks.printReceipt("JAM-1"));
            Throwable jam = Timing.measureFailure(jammed::get).value();

            assertThat(Timing.causedBy(jam, IllegalStateException.class)).as("замятие бумаги дошло до кассы").isTrue();

            Future<String> next = executor.submit(() -> tasks.printReceipt("C-1"));

            assertThat(next.get()).as("чек после замятия").isEqualTo("напечатан: C-1");
        }

        assertThat(printer.printed()).containsExactly("C-1");
    }
}
