package com.example.vtcourse.orderedpayments;

/**
 * Имитация внешней системы банка: антифрод-проверка платежа перед проведением.
 *
 * <p>Почему проверка занимает разное время:
 * <ul>
 *     <li>один платёж проверяется 25 мс, другой — 76 мс;</li>
 *     <li>платёж, пришедший позже, может закончить проверку раньше.</li>
 * </ul>
 *
 * <p>Почему время не случайное:
 * <ul>
 *     <li>задержка задана формулой;</li>
 *     <li>каждый запуск даёт один и тот же вывод.</li>
 * </ul>
 */
public class BankGateway {

    // минимальное время проверки одного платежа, мс
    private static final int BASE_DELAY_MS = 20;

    // разброс времени проверки: к минимальному времени добавляется от 0 до 59 мс
    private static final int DELAY_SPREAD_MS = 60;

    // множитель перемешивает время: соседние номера платежей получают разную задержку
    private static final int DELAY_MIXER = 37;

    /**
     * Проверяет платёж: блокирует текущий поток на время проверки.
     *
     * <p>Если текущий поток виртуальный:
     * <ul>
     *     <li>на время {@code Thread.sleep} он снимается с <b>carrier</b>;</li>
     *     <li><b>carrier</b> выполняет другие виртуальные потоки.</li>
     * </ul>
     *
     * @param payment платёж, который надо проверить
     * @throws InterruptedException если поток прервали во время проверки
     */
    public void check(Payment payment) throws InterruptedException {
        Thread.sleep(delayMillis(payment));
    }

    /**
     * Считает, сколько миллисекунд займёт проверка платежа.
     *
     * <p>Формула: {@code BASE_DELAY_MS + (sequenceNumber * DELAY_MIXER) % DELAY_SPREAD_MS}.
     *
     * <p>Примеры:
     * <ul>
     *     <li>платёж номер 1 проверяется 20 + 37 = 57 мс;</li>
     *     <li>платёж номер 5 проверяется 20 + 5 = 25 мс.</li>
     * </ul>
     *
     * @param payment платёж
     * @return время проверки в миллисекундах
     */
    public long delayMillis(Payment payment) {
        // номер платежа у клиента, например 5
        int sequenceNumber = payment.sequenceNumber();

        // добавка к минимальному времени: от 0 до 59 мс
        int extraMillis = (sequenceNumber * DELAY_MIXER) % DELAY_SPREAD_MS;

        return BASE_DELAY_MS + extraMillis;
    }
}
