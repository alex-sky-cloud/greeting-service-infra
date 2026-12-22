package com.example.vtcourse.t03.demos.tariffinit;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TariffInitPinningDemo {

    private static final long START = System.currentTimeMillis();

    private static final long TARIFF_DOWNLOAD_MILLIS = 300;

    private static final long HEALTH_CHECK_DELAY_MILLIS = 100;

    static class Tariffs {

        static final Map<String, Integer> RATES;

        static {
            log("static-блок Tariffs: качаю тарифы по сети");

            // загрузка тарифов по сети
            sleep(TARIFF_DOWNLOAD_MILLIS);

            RATES = Map.of("standard", 100);

            log("static-блок Tariffs: тарифы загружены");
        }
    }

    static void checkout() {
        // первое обращение к Tariffs: JVM запускает static-блок в этом виртуальном потоке
        int rate = Tariffs.RATES.get("standard");

        log("тариф получен: " + rate);
    }

    static void healthCheck() {
        log("health-check ответил");
    }

    public static void main(String[] args) throws InterruptedException {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // виртуальный поток checkout-1 оформляет заказ
            executor.submit(() -> runNamed("checkout-1", TariffInitPinningDemo::checkout));

            Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

            // виртуальный поток health-check показывает, свободен ли carrier
            executor.submit(() -> runNamed("health-check", TariffInitPinningDemo::healthCheck));
        }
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
