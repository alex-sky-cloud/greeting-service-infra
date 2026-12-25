package com.example.pinninglab.thirdparty.pdf;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;

/**
 * Движок PDF, в котором C-код вызывает Java-метод, а тот ждёт диск.
 *
 * <p>Класс изображает стороннюю библиотеку. Сервис вызывает только {@link #render(String)}.
 *
 * <p>Цепочка вызовов:
 * <ul>
 *     <li>{@code render} вызывает C-функцию {@code qsort};</li>
 *     <li>{@code qsort} кладёт native frame на стек виртуального потока;</li>
 *     <li>{@code qsort} сравнивает элементы через Java-метод {@link #compareGlyphs};</li>
 *     <li>{@code compareGlyphs} вызывает {@link #loadFont};</li>
 *     <li>{@code loadFont} делает {@code Thread.sleep}.</li>
 * </ul>
 *
 * <p>Почему это pinning:
 * <ul>
 *     <li>виртуальный поток пытается park на {@code Thread.sleep};</li>
 *     <li>JVM не может скопировать native frame в Java heap;</li>
 *     <li>поток остаётся на carrier;</li>
 *     <li>JFR пишет событие {@code jdk.VirtualThreadPinned}.</li>
 * </ul>
 */
public final class NativeCallbackPdfEngine implements PdfEngine {

    /** Сколько миллисекунд {@link #loadFont()} изображает чтение шрифта с диска. */
    private static final long FONT_LOAD_MILLIS = 200;

    /** Сколько чисел лежит в массиве для {@code qsort}. Двух элементов достаточно, чтобы C вызвал сравнение. */
    private static final int GLYPH_COUNT = 2;

    /**
     * Адрес Java-метода {@link #compareGlyphs} в native-памяти.
     *
     * <p>C-функция {@code qsort} получает этот адрес третьим аргументом и вызывает его как функцию сравнения.
     */
    private static final MemorySegment COMPARE_STUB = createCompareStub();

    /**
     * Печатает PDF-счёт. На время вызова на стеке виртуального потока лежит native frame {@code qsort}.
     *
     * <p>Что делают объекты Foreign Function and Memory API в этом методе:
     * <ul>
     *     <li>{@code Arena} — область native-памяти вне Java heap; по выходе из {@code try} JVM её освобождает;</li>
     *     <li>{@code MemorySegment glyphs} — окно в эту область: два {@code int}, которые сравнивает {@code qsort};</li>
     *     <li>{@code qsort} нужен не ради порядка чисел, а чтобы на стеке появился native frame и C вызвал {@link #compareGlyphs}.</li>
     * </ul>
     *
     * @param orderId номер заказа, например {@code order-7}
     * @return байты PDF
     */
    @Override
    public byte[] render(String orderId) {
        // Arena — область native-памяти вне Java heap.
        // По выходе из try JVM освобождает эту область.
        try (Arena arena = Arena.ofConfined()) {
            // MemorySegment — окно в native-память: два int, которые будет сравнивать qsort.
            MemorySegment glyphs = arena.allocateFrom(ValueLayout.JAVA_INT, 2, 1);

            // qsort — сортировка из стандартной библиотеки C.
            // Она нужна не ради порядка чисел, а чтобы на стеке появился native frame.
            // Пока qsort сравнивает элементы, он вызывает Java-метод compareGlyphs.
            NativeC.qsort(glyphs, GLYPH_COUNT, COMPARE_STUB);
        }
        return ("%PDF native-callback " + orderId).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Сравнивает два числа в native-памяти.
     *
     * <p>Этот метод вызывает C-функция {@code qsort}, а не Java-код сервиса.
     *
     * <p>Порядок внутри метода:
     * <ul>
     *     <li>сначала {@link #loadFont} изображает чтение шрифта с диска;</li>
     *     <li>затем метод читает два {@code int} из native-памяти и возвращает результат сравнения.</li>
     * </ul>
     *
     * @param left  адрес первого int в native-памяти
     * @param right адрес второго int в native-памяти
     * @return отрицательное число, ноль или положительное, как требует {@code qsort}
     */
    static int compareGlyphs(MemorySegment left, MemorySegment right) {
        loadFont();
        return Integer.compare(left.get(ValueLayout.JAVA_INT, 0), right.get(ValueLayout.JAVA_INT, 0));
    }

    /**
     * Изображает чтение шрифта с диска.
     *
     * <p>Почему {@code Thread.sleep} здесь закрепляет виртуальный поток:
     * <ul>
     *     <li>вызов идёт из {@link #compareGlyphs};</li>
     *     <li>{@code compareGlyphs} уже вызван из C-функции {@code qsort};</li>
     *     <li>на стеке ещё лежит native frame;</li>
     *     <li>JVM не может park и держит carrier.</li>
     * </ul>
     */
    private static void loadFont() {
        try {
            Thread.sleep(FONT_LOAD_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("шрифт не загружен", interrupted);
        }
    }

    /**
     * Собирает адрес, по которому C-код может вызвать {@link #compareGlyphs}.
     *
     * <p>Шаги:
     * <ul>
     *     <li>{@code MethodHandle} — ссылка на Java-метод {@code compareGlyphs};</li>
     *     <li>{@code FunctionDescriptor} — сигнатура C-функции сравнения: два адреса {@code int}, результат {@code int};</li>
     *     <li>{@code upcallStub} кладёт в native-память переходник: C вызывает адрес, JVM входит в Java-метод;</li>
     *     <li>{@code Arena.global()} держит переходник до конца работы JVM, потому что {@code qsort} вызывают много раз.</li>
     * </ul>
     *
     * @return адрес переходника в native-памяти
     */
    private static MemorySegment createCompareStub() {
        try {
            // MethodHandle — ссылка на Java-метод compareGlyphs, которую JVM передаст в C.
            MethodHandle compare = MethodHandles.lookup().findStatic(
                    NativeCallbackPdfEngine.class,
                    "compareGlyphs",
                    MethodType.methodType(int.class, MemorySegment.class, MemorySegment.class));
            // FunctionDescriptor — как C видит compareGlyphs: int f(int*, int*).
            FunctionDescriptor descriptor = FunctionDescriptor.of(
                    ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS.withTargetLayout(ValueLayout.JAVA_INT),
                    ValueLayout.ADDRESS.withTargetLayout(ValueLayout.JAVA_INT));
            // upcallStub кладёт переходник в native-память: C вызывает адрес, JVM входит в compareGlyphs.
            return NativeC.linker().upcallStub(compare, descriptor, Arena.global());
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("callback для qsort не создан", failure);
        }
    }
}
