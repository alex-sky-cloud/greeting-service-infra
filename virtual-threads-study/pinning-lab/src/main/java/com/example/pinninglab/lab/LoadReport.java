package com.example.pinninglab.lab;

/**
 * Итог одной нагрузки на сервис отчётов.
 *
 * <p>Что значат поля:
 * <ul>
 *     <li>{@code pingMaxMillis} растёт, когда carrier заняты pinning и {@code /ping} стоит в очереди;</li>
 *     <li>{@code carriersMax} больше {@code carriersBefore}, если планировщик добавил запасной carrier.</li>
 * </ul>
 *
 * @param target         путь, который нагружали, например {@code /reports/native-blocking}
 * @param requests       сколько запросов на печать PDF ушло одновременно
 * @param failed         сколько из них вернули не HTTP 200
 * @param totalMillis    за сколько миллисекунд ответили все запросы на печать
 * @param pingMaxMillis  самая долгая задержка {@code /ping}, пока шла печать
 * @param pingAvgMillis  средняя задержка {@code /ping}, пока шла печать
 * @param carriersBefore сколько carrier было у планировщика перед нагрузкой
 * @param carriersMax    наибольшее число carrier, пока шла печать
 */
public record LoadReport(
        String target,
        int requests,
        int failed,
        long totalMillis,
        long pingMaxMillis,
        long pingAvgMillis,
        int carriersBefore,
        int carriersMax) {
}
