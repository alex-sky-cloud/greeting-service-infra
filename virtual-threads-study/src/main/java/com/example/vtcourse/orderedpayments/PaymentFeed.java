package com.example.vtcourse.orderedpayments;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Входящий поток платежей трёх клиентов, перемешанный так, как платежи приходят в банк.
 *
 * <p>Клиенты и число платежей:
 * <ul>
 *     <li>Иванов — 10 платежей;</li>
 *     <li>Петров — 5 платежей;</li>
 *     <li>Сидорова — 7 платежей.</li>
 * </ul>
 *
 * <p>Суммы:
 * <ul>
 *     <li>первый платёж каждого клиента — пополнение на 1000 руб.;</li>
 *     <li>все следующие платежи — списание по 100 руб.;</li>
 *     <li>если списание проведут раньше пополнения, на счёте будет 0 руб., и банк его отклонит.</li>
 * </ul>
 */
public final class PaymentFeed {

    // сумма первого платежа клиента: пополнение, руб.
    private static final long FIRST_DEPOSIT = 1000;

    // сумма каждого следующего платежа: списание, руб.
    private static final long WITHDRAWAL = -100;

    private PaymentFeed() {
    }

    /**
     * Возвращает, сколько платежей у каждого клиента.
     *
     * @return карта «имя клиента → число платежей» в порядке Иванов, Петров, Сидорова
     */
    public static Map<String, Integer> paymentCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("Иванов", 10);
        counts.put("Петров", 5);
        counts.put("Сидорова", 7);
        return counts;
    }

    /**
     * Строит список платежей в порядке поступления.
     *
     * <ul>
     *     <li>платежи клиентов чередуются по кругу: Иванов 1, Петров 1, Сидорова 1, Иванов 2, Петров 2 и так далее;</li>
     *     <li>когда у клиента платежи закончились, круг продолжается без него.</li>
     * </ul>
     *
     * @return все 22 платежа в порядке поступления
     */
    public static List<Payment> arrivalOrder() {
        Map<String, Integer> counts = paymentCounts();
        int maxCount = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        List<Payment> payments = new ArrayList<>();

        for (int sequenceNumber = 1; sequenceNumber <= maxCount; sequenceNumber++) {
            for (Map.Entry<String, Integer> client : counts.entrySet()) {
                if (sequenceNumber <= client.getValue()) {
                    payments.add(new Payment(client.getKey(), sequenceNumber, amountFor(sequenceNumber)));
                }
            }
        }

        return payments;
    }

    /**
     * Возвращает сумму платежа по его номеру у клиента.
     *
     * @param sequenceNumber номер платежа у клиента
     * @return 1000 руб. для первого платежа, минус 100 руб. для остальных
     */
    private static long amountFor(int sequenceNumber) {
        if (sequenceNumber == 1) {
            return FIRST_DEPOSIT;
        }

        return WITHDRAWAL;
    }
}
