package com.example.pinninglab.thirdparty.pdf;

/**
 * Публичный API сторонней библиотеки печати PDF.
 *
 * <p>Пакет {@code thirdparty.pdf} изображает чужой jar из Maven Central.
 * <ul>
 *     <li>сервис видит только этот интерфейс;</li>
 *     <li>сервис не знает, что внутри реализации: Java-код или вызов C;</li>
 *     <li>код пакета в задачах менять не нужно.</li>
 * </ul>
 */
public interface PdfEngine {

    /**
     * Печатает PDF-счёт по заказу.
     *
     * <p>Метод блокирует вызывающий поток примерно на 200 мс.
     *
     * @param orderId номер заказа, например {@code order-7}
     * @return байты PDF
     */
    byte[] render(String orderId);
}
