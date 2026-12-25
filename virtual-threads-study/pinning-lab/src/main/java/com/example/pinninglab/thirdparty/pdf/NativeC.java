package com.example.pinninglab.thirdparty.pdf;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * Вызовы двух функций C из системной библиотеки через Foreign Function and Memory API.
 *
 * <p>Какие функции вызывает класс:
 * <ul>
 *     <li>{@code sleepInC} — {@code Sleep} в Windows или {@code usleep} в Linux и macOS;</li>
 *     <li>{@code qsort} — сортировка массива {@code int}; сравнение делает Java-метод, адрес которого передали третьим аргументом.</li>
 * </ul>
 *
 * <p>Оба вызова кладут native frame на стек текущего потока.
 * Свой C-код компилировать не нужно: функции уже есть в системе.
 */
final class NativeC {

    /**
     * Связка JVM с C.
     *
     * <p>Через этот объект создают:
     * <ul>
     *     <li>вызов C из Java — {@code downcallHandle};</li>
     *     <li>вызов Java из C — {@code upcallStub}.</li>
     * </ul>
     */
    private static final Linker LINKER = Linker.nativeLinker();

    /** {@code true}, если процесс запущен на Windows: тогда сон идёт через {@code Sleep}, иначе через {@code usleep}. */
    private static final boolean WINDOWS = System.getProperty("os.name").toLowerCase().contains("win");

    /** Сколько микросекунд в одной миллисекунде: {@code usleep} принимает микросекунды, а не миллисекунды. */
    private static final long MICROS_IN_MILLI = 1_000;

    /** Готовый вызов C-функции сна. Собирается один раз при загрузке класса. */
    private static final MethodHandle SLEEP = sleepHandle();

    /**
     * Готовый вызов C-функции {@code qsort}.
     *
     * <p>Аргументы C-функции:
     * <ul>
     *     <li>адрес массива;</li>
     *     <li>число элементов;</li>
     *     <li>размер одного элемента в байтах;</li>
     *     <li>адрес функции сравнения.</li>
     * </ul>
     */
    private static final MethodHandle QSORT = LINKER.downcallHandle(
            LINKER.defaultLookup().find("qsort").orElseThrow(),
            FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));

    /**
     * Закрытый конструктор: у класса только статические методы.
     */
    private NativeC() {
    }

    /**
     * Блокирует текущий поток внутри C-функции сна.
     *
     * <p>Почему JFR не пишет {@code jdk.VirtualThreadPinned}:
     * <ul>
     *     <li>на стеке лежит native frame;</li>
     *     <li>поток операционной системы стоит внутри C;</li>
     *     <li>Java-код в эти миллисекунды не выполняется;</li>
     *     <li>виртуальный поток не пытается park.</li>
     * </ul>
     *
     * @param millis сколько миллисекунд ждать
     */
    static void sleepInC(int millis) {
        try {
            if (WINDOWS) {
                // Sleep в kernel32 принимает миллисекунды.
                SLEEP.invokeExact(millis);
            } else {
                // usleep принимает микросекунды, поэтому millis умножается на 1000.
                int result = (int) SLEEP.invokeExact((int) (millis * MICROS_IN_MILLI));
            }
        } catch (Throwable failure) {
            throw new IllegalStateException("C-функция сна не сработала", failure);
        }
    }

    /**
     * Сортирует массив int функцией C {@code qsort}.
     *
     * <p>Зачем вызов в лаборатории:
     * <ul>
     *     <li>сравнение элементов выполняет Java-метод, чей адрес лежит в {@code comparatorStub};</li>
     *     <li>пока C сравнивает элементы, на стеке виртуального потока лежит native frame;</li>
     *     <li>если Java-метод в этот момент делает {@code Thread.sleep}, поток закрепляется на carrier.</li>
     * </ul>
     *
     * @param array          массив int в native-памяти, не в Java heap
     * @param length         число элементов
     * @param comparatorStub адрес Java-метода сравнения, который собрал {@code Linker.upcallStub}
     */
    static void qsort(MemorySegment array, long length, MemorySegment comparatorStub) {
        try {
            QSORT.invokeExact(array, length, ValueLayout.JAVA_INT.byteSize(), comparatorStub);
        } catch (Throwable failure) {
            throw new IllegalStateException("qsort не сработал", failure);
        }
    }

    /**
     * Возвращает системный {@code Linker} для сборки upcall stub.
     *
     * @return тот же {@code Linker}, которым этот класс вызывает C
     */
    static Linker linker() {
        return LINKER;
    }

    /**
     * Собирает вызов C-функции сна для текущей ОС.
     *
     * <p>Какую функцию ищет метод:
     * <ul>
     *     <li>Windows — {@code Sleep} в библиотеке {@code kernel32};</li>
     *     <li>Linux и macOS — {@code usleep} в стандартной библиотеке C.</li>
     * </ul>
     *
     * @return {@code MethodHandle} на {@code Sleep} или {@code usleep}
     */
    private static MethodHandle sleepHandle() {
        if (WINDOWS) {
            MemorySegment sleep = SymbolLookup.libraryLookup("kernel32", Arena.global()).find("Sleep").orElseThrow();
            return LINKER.downcallHandle(sleep, FunctionDescriptor.ofVoid(ValueLayout.JAVA_INT));
        }
        MemorySegment usleep = LINKER.defaultLookup().find("usleep").orElseThrow();
        return LINKER.downcallHandle(usleep, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
    }
}
