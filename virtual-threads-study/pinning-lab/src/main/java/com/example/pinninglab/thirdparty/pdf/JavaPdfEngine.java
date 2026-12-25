package com.example.pinninglab.thirdparty.pdf;

import java.nio.charset.StandardCharsets;

/**
 * Движок PDF, написанный целиком на Java.
 *
 * <p>Пока метод {@link #loadFont()} ждёт диск:
 * <ul>
 *     <li>на стеке виртуального потока только Java-кадры;</li>
 *     <li>JVM делает unmount;</li>
 *     <li>carrier обслуживает другие запросы;</li>
 *     <li>pinning нет — это эталон для сравнения с native-движками.</li>
 * </ul>
 */
public final class JavaPdfEngine implements PdfEngine {

    /** Сколько миллисекунд {@link #loadFont()} изображает чтение шрифта с диска. */
    private static final long FONT_LOAD_MILLIS = 200;

    /**
     * Печатает PDF-счёт.
     *
     * <p>Порядок:
     * <ul>
     *     <li>сначала {@link #loadFont} изображает чтение шрифта;</li>
     *     <li>затем метод возвращает байты PDF.</li>
     * </ul>
     *
     * @param orderId номер заказа, например {@code order-7}
     * @return байты PDF
     */
    @Override
    public byte[] render(String orderId) {
        loadFont();
        return ("%PDF java " + orderId).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Изображает чтение шрифта с диска.
     *
     * <p>Почему pinning нет:
     * <ul>
     *     <li>ожидание идёт в Java-коде {@code Thread.sleep};</li>
     *     <li>native frame на стеке нет;</li>
     *     <li>виртуальный поток паркуется и отпускает carrier.</li>
     * </ul>
     */
    private void loadFont() {
        try {
            Thread.sleep(FONT_LOAD_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("шрифт не загружен", interrupted);
        }
    }
}
