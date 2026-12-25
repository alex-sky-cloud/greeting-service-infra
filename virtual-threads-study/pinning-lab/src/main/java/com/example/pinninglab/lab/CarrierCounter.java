package com.example.pinninglab.lab;

import java.util.List;

/**
 * Считает carrier планировщика виртуальных потоков.
 *
 * <p>Каждый carrier:
 * <ul>
 *     <li>это платформенный поток класса {@code jdk.internal.misc.CarrierThread};</li>
 *     <li>он работает в {@code ForkJoinPool} планировщика;</li>
 *     <li>в дампе потоков у него имя {@code ForkJoinPool-1-worker-N}.</li>
 * </ul>
 */
final class CarrierCounter {

    /** Полное имя класса carrier в JDK: по нему метод отличает carrier от остальных платформенных потоков. */
    private static final String CARRIER_CLASS = "jdk.internal.misc.CarrierThread";

    /**
     * Закрытый конструктор: у класса только статические методы.
     */
    private CarrierCounter() {
    }

    /**
     * Возвращает имена всех живых carrier.
     *
     * <p>Метод смотрит дамп всех потоков JVM и оставляет только потоки класса {@link #CARRIER_CLASS}.
     *
     * @return имена, например {@code ForkJoinPool-1-worker-1}
     */
    static List<String> carrierNames() {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(thread -> thread.getClass().getName().equals(CARRIER_CLASS))
                .map(Thread::getName)
                .sorted()
                .toList();
    }

    /**
     * Возвращает, сколько carrier живо сейчас.
     *
     * @return число carrier
     */
    static int count() {
        return carrierNames().size();
    }
}
