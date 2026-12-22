package com.example.vtcourse.t03.demos.diagnostics;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PinningDiagnosticsDemo {

    private static final long START = System.currentTimeMillis();

    private static final int ORDER_REQUESTS = 1000;

    private static final long PAYMENT_WAIT_MILLIS = 60_000;

    private static final long TARIFF_DOWNLOAD_MILLIS = 30_000;

    private static final long ORDERS_PARK_DELAY_MILLIS = 500;

    private static final long HEALTH_CHECK_DELAY_MILLIS = 100;

    static class Tariffs {

        static final Map<String, Integer> RATES;

        static {
            log("static-блок Tariffs: качаю тарифы по сети 30 секунд");

            // загрузка тарифов по сети
            sleep(TARIFF_DOWNLOAD_MILLIS);

            RATES = Map.of("standard", 100);

            log("static-блок Tariffs: тарифы загружены");
        }
    }

    static void waitPayment() {
        // ожидание ответа платёжного шлюза: виртуальный поток делает unmount
        sleep(PAYMENT_WAIT_MILLIS);
    }

    static void loadTariffs() {
        // первое обращение к Tariffs: static-блок закрепляет единственный carrier на 30 секунд
        int rate = Tariffs.RATES.get("standard");

        log("тариф получен: " + rate);
    }

    public static void main(String[] args) throws InterruptedException {
        log("pid процесса: " + ProcessHandle.current().pid());

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // 1000 виртуальных потоков заказов ждут платёжный шлюз 60 секунд
            for (int index = 1; index <= ORDER_REQUESTS; index++) {
                String name = "order-" + index;

                executor.submit(() -> runNamed(name, PinningDiagnosticsDemo::waitPayment));
            }

            Thread.sleep(ORDERS_PARK_DELAY_MILLIS);

            // виртуальный поток tariffs-loader закрепляет carrier
            executor.submit(() -> runNamed("tariffs-loader", PinningDiagnosticsDemo::loadTariffs));

            Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

            // виртуальный поток health-check ждёт свободный carrier в очереди планировщика
            executor.submit(() -> runNamed("health-check", () -> log("health-check ответил")));

            log("во втором терминале запустите PinningInspect.java и вставьте этот pid");
        }

        log("все заказы завершены");
    }

    static void runNamed(String name, Runnable action) {
        Thread.currentThread().setName(name);

        action.run();
    }

    static void log(String message) {
        long elapsed = System.currentTimeMillis() - START;

        System.out.println(elapsed + " ms, " + Thread.currentThread().getName() + ": " + message);
    }

    static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
