package com.example.vtcourse.t03.demos.nativestamp;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NativeStampPinningDemo {

    private static final long START = System.currentTimeMillis();

    private static final int STAMP_MILLIS = 300;

    private static final int MICROS_IN_MILLI = 1000;

    private static final long HEALTH_CHECK_DELAY_MILLIS = 100;

    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

    // C-функция сна: Sleep(миллисекунды) на Windows, usleep(микросекунды) на Linux
    private static final MethodHandle SLEEP_IN_C = findSleepInC();

    // имитация C-библиотеки печати PDF: штамп ставится 300 мс внутри C-кода
    static class PdfStamp {

        void stamp(String document) {
            log("ставлю штамп на " + document + " в C-коде");

            sleepInC(STAMP_MILLIS);

            log("штамп на " + document + " поставлен");
        }
    }

    public static void main(String[] args) throws InterruptedException {
        PdfStamp pdfStamp = new PdfStamp();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // виртуальный поток stamp-1 вызывает C-код библиотеки печати
            executor.submit(() -> runNamed("stamp-1", () -> pdfStamp.stamp("invoice-1.pdf")));

            Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

            // виртуальный поток health-check показывает, свободен ли carrier
            executor.submit(() -> runNamed("health-check", () -> log("health-check ответил")));
        }
    }

    private static MethodHandle findSleepInC() {
        Linker linker = Linker.nativeLinker();

        if (WINDOWS) {
            SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());

            return linker.downcallHandle(
                    kernel32.find("Sleep").orElseThrow(),
                    FunctionDescriptor.ofVoid(ValueLayout.JAVA_INT));
        }

        return linker.downcallHandle(
                linker.defaultLookup().find("usleep").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
    }

    static void sleepInC(int millis) {
        try {
            if (WINDOWS) {
                SLEEP_IN_C.invokeExact(millis);
            } else {
                int ignored = (int) SLEEP_IN_C.invokeExact(millis * MICROS_IN_MILLI);
            }
        } catch (Throwable e) {
            throw new IllegalStateException("C-функция сна не выполнена", e);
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
}
