package com.example.pinninglab.report;

/**
 * Тело ответа {@code GET /reports/...}.
 *
 * @param orderId  номер заказа
 * @param engine   имя движка PDF
 * @param pdfBytes размер PDF в байтах
 * @param mode     {@code direct} — библиотеку вызвал поток запроса; {@code isolated} — {@link IsolatedPdfService}
 * @param thread   поток, который обработал HTTP-запрос
 */
public record ReportResponse(String orderId, String engine, int pdfBytes, String mode, String thread) {
}
