package com.example.vtcourse.orderedpayments;

import java.util.Collection;
import java.util.List;

/**
 * Печатает итог прогона: журнал каждого счёта и сравнение времени.
 */
public final class PaymentReport {

    private PaymentReport() {
    }

    /**
     * Печатает итог прогона.
     *
     * <ul>
     *     <li>по каждому клиенту: порядок проведённых платежей, отклонённые платежи и баланс;</li>
     *     <li>фактическое время;</li>
     *     <li>время, которое заняла бы обработка всех платежей одним потоком.</li>
     * </ul>
     *
     * @param accounts      счета клиентов после завершения обработки
     * @param elapsedMillis сколько миллисекунд заняла обработка на самом деле
     * @param bank          проверка банка; по ней считается время обработки одним потоком
     */
    public static void print(Collection<ClientAccount> accounts, long elapsedMillis, BankGateway bank) {
        System.out.println();
        System.out.println("Итог по счетам:");

        for (ClientAccount account : accounts) {
            String verdict = account.isStrictlyOrdered() ? "порядок соблюдён" : "ПОРЯДОК НАРУШЕН";
            System.out.printf("  %-9s проведены %s, отклонены %s, баланс %d руб. — %s%n",
                    account.getClientName(),
                    account.getAppliedNumbers(),
                    account.getRejectedNumbers(),
                    account.getBalance(),
                    verdict);
        }

        List<Payment> payments = PaymentFeed.arrivalOrder();
        long singleThreadMillis = 0;

        for (Payment payment : payments) {
            singleThreadMillis += bank.delayMillis(payment);
        }

        System.out.println();
        System.out.printf("Фактическое время: %d мс%n", elapsedMillis);
        System.out.printf("Если провести все платежи (%d шт.) одним потоком: %d мс%n", payments.size(), singleThreadMillis);
    }
}
