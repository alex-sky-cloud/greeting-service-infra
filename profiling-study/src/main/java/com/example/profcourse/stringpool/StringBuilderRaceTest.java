package com.example.profcourse.stringpool;

import java.util.concurrent.CyclicBarrier;

/**
 * Два потока одновременно вызывают append на одном StringBuilder.
 * Класс печатает только строку, которая не собралась целиком.
 */
public final class StringBuilderRaceTest {

    private static final int ATTEMPT_COUNT = 10_000;

    private static final String ORDER_TEXT = "order";

    private static final String PAYMENT_TEXT = "pay";

    private static final String ORDER_PAY = "orderpay";

    private static final String PAY_ORDER = "payorder";

    private StringBuilderRaceTest() {
    }

    public static void main(String[] args) throws Exception {
        for (int attempt = 0; attempt < ATTEMPT_COUNT; attempt++) {
            StringBuilder builder = new StringBuilder();
            CyclicBarrier startBarrier = new CyclicBarrier(2);

            Thread orderThread = new Thread(() -> appendAfterStart(builder, ORDER_TEXT, startBarrier));
            Thread paymentThread = new Thread(() -> appendAfterStart(builder, PAYMENT_TEXT, startBarrier));

            orderThread.start();
            paymentThread.start();
            orderThread.join();
            paymentThread.join();

            String builtText = builder.toString();
            if (!ORDER_PAY.equals(builtText) && !PAY_ORDER.equals(builtText)) {
                // Эта строка помогает выявить гонку: два потока пишут в один StringBuilder, и результат может быть повреждён.
                System.out.println(builtText);
            }
        }
    }

    private static void appendAfterStart(StringBuilder builder, String text, CyclicBarrier startBarrier) {
        try {
            startBarrier.await();
            builder.append(text);
        } catch (Exception startFailed) {
            throw new IllegalStateException(startFailed);
        }
    }
}
