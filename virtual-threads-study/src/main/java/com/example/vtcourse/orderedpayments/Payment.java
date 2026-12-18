package com.example.vtcourse.orderedpayments;

/**
 * Один платёж клиента.
 *
 * <ul>
 *     <li>платежи одного клиента приходят с номерами 1, 2, 3 и так далее;</li>
 *     <li>номер показывает порядок поступления;</li>
 *     <li>банк обязан провести платежи клиента в этом порядке.</li>
 * </ul>
 *
 * @param clientName     имя клиента, например {@code "Иванов"}; по имени выбирается очередь клиента
 * @param sequenceNumber номер платежа у этого клиента в порядке поступления: 1, 2, 3 ...
 * @param amount         сумма в рублях: положительная — пополнение, отрицательная — списание
 */
public record Payment(String clientName, int sequenceNumber, long amount) {
}
