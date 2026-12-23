package com.example.vtcourse.t03.printer;

import com.example.vtcourse.t03.printer.domain.ReceiptPrinter;
import com.example.vtcourse.t03.printer.service.QueuePrinter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/** Пример очереди печати рядом с задачей 03.3. */
@DisplayName("QueuePrinter. Очередь печати без tryLock")
class QueuePrinterTest {

    @Test
    @DisplayName("десять касс кладут чеки в очередь, воркер печатает Q-1 … Q-10")
    void tenCashDesksFifo() {
        ReceiptPrinter printer = new ReceiptPrinter();

        try (QueuePrinter queuePrinter = new QueuePrinter(printer);
             ExecutorService clients = Executors.newSingleThreadExecutor(
                     Thread.ofVirtual().name("cash-", 1).factory())) {
            queuePrinter.start();
            clients.execute(() -> queuePrinter.printReceipt("Q-1"));
            clients.execute(() -> queuePrinter.printReceipt("Q-2"));
            clients.execute(() -> queuePrinter.printReceipt("Q-3"));
            clients.execute(() -> queuePrinter.printReceipt("Q-4"));
            clients.execute(() -> queuePrinter.printReceipt("Q-5"));
            clients.execute(() -> queuePrinter.printReceipt("Q-6"));
            clients.execute(() -> queuePrinter.printReceipt("Q-7"));
            clients.execute(() -> queuePrinter.printReceipt("Q-8"));
            clients.execute(() -> queuePrinter.printReceipt("Q-9"));
            clients.execute(() -> queuePrinter.printReceipt("Q-10"));
        }

        for (String receiptId : printer.printed()) {
            System.out.println(receiptId);
        }

        assertThat(printer.printed()).containsExactly(
                "Q-1", "Q-2", "Q-3", "Q-4", "Q-5", "Q-6", "Q-7", "Q-8", "Q-9", "Q-10");
    }
}
