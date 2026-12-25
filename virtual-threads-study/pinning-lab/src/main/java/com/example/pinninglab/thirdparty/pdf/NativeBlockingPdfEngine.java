package com.example.pinninglab.thirdparty.pdf;

import java.nio.charset.StandardCharsets;

/**
 * Движок PDF, в котором C-код сам ждёт системным вызовом.
 *
 * <p>Что происходит в {@link #render(String)}:
 * <ul>
 *     <li>метод вызывает C-функцию сна;</li>
 *     <li>на стеке лежит native frame;</li>
 *     <li>поток операционной системы заблокирован внутри C;</li>
 *     <li>Java-код в эти 200 мс не выполняется.</li>
 * </ul>
 *
 * <p>Чем это отличается от {@link NativeCallbackPdfEngine}:
 * <ul>
 *     <li>виртуальный поток не пытается park, поэтому JFR не пишет {@code jdk.VirtualThreadPinned};</li>
 *     <li>carrier всё равно занят все 200 мс: native frame снять в кучу нельзя.</li>
 * </ul>
 */
public final class NativeBlockingPdfEngine implements PdfEngine {

    /** Сколько миллисекунд C-функция сна держит поток операционной системы. */
    private static final int DISK_WAIT_MILLIS = 200;

    /**
     * Печатает PDF-счёт. Ожидание идёт внутри C, не в {@code Thread.sleep}.
     *
     * @param orderId номер заказа, например {@code order-7}
     * @return байты PDF
     */
    @Override
    public byte[] render(String orderId) {
        // Sleep / usleep блокирует поток ОС. Java-код в эти 200 мс не выполняется.
        NativeC.sleepInC(DISK_WAIT_MILLIS);
        return ("%PDF native-blocking " + orderId).getBytes(StandardCharsets.UTF_8);
    }
}
