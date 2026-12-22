package com.example.vtcourse.t03.demos.tariffwait;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TariffWaitPinningDemo {

    private static final long START = System.currentTimeMillis();

    private static final long TARIFF_DOWNLOAD_MILLIS = 300;

    private static final long HEALTH_CHECK_DELAY_MILLIS = 100;

    private static final int CHECKOUT_REQUESTS = 3;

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

    static boolean byName;

    static void checkout() throws ClassNotFoundException {
        if (byName) {
            // вариант 2: класс по имени из конфигурации
            Class.forName(Tariffs.class.getName());
        } else {
            // вариант 1: обычное чтение поля
            int rate = Tariffs.RATES.get("standard");
        }

        log("тарифы готовы");
    }

    static void healthCheck() {
        log("health-check ответил");
    }

    public static void main(String[] args) throws InterruptedException {
        byName = args.length > 0 && args[0].equals("forName");

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // три виртуальных потока checkout почти одновременно впервые обращаются к Tariffs
            for (int index = 1; index <= CHECKOUT_REQUESTS; index++) {
                String name = "checkout-" + index;

                executor.submit(() -> runNamed(name, () -> {
                    try {
                        checkout();
                    } catch (ClassNotFoundException e) {
                        throw new IllegalStateException(e);
                    }
                }));
            }

            Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

            // виртуальный поток health-check показывает, свободен ли второй carrier
            executor.submit(() -> runNamed("health-check", TariffWaitPinningDemo::healthCheck));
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
