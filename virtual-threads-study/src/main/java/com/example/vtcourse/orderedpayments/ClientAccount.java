package com.example.vtcourse.orderedpayments;

import java.util.ArrayList;
import java.util.List;

/**
 * Счёт одного клиента: баланс и журнал проведённых и отклонённых платежей.
 *
 * <p>Класс намеренно не потокобезопасный:
 * <ul>
 *     <li>в нём нет {@code synchronized}, lock и атомарных полей;</li>
 *     <li>с объектом {@code ClientAccount} работает только поток очереди этого клиента;</li>
 *     <li>гонки за поле {@code balance} поэтому нет.</li>
 * </ul>
 *
 * <p>Когда главный поток может читать журнал:
 * <ul>
 *     <li>только после {@code close()} очереди;</li>
 *     <li>{@code close()} ждёт завершения потока очереди;</li>
 *     <li>после этого главный поток видит все записи, которые сделал поток очереди.</li>
 * </ul>
 */
public class ClientAccount {

    private final String clientName;

    private long balance;

    private final List<Integer> appliedNumbers = new ArrayList<>();

    private final List<Integer> rejectedNumbers = new ArrayList<>();

    /**
     * Создаёт пустой счёт с нулевым балансом.
     *
     * @param clientName имя клиента, например {@code "Петров"}
     */
    public ClientAccount(String clientName) {
        this.clientName = clientName;
    }

    /**
     * Проводит платёж по счёту.
     *
     * <ul>
     *     <li>пополнение проходит всегда;</li>
     *     <li>списание проходит, только если на счёте хватает денег;</li>
     *     <li>если денег не хватает, платёж попадает в список отклонённых;</li>
     *     <li>порядок важен: списание раньше пополнения банк отклонит.</li>
     * </ul>
     *
     * @param payment платёж этого клиента
     * @return {@code true}, если платёж проведён; {@code false}, если отклонён из-за нехватки денег
     */
    public boolean apply(Payment payment) {
        long newBalance = balance + payment.amount();

        if (newBalance < 0) {
            rejectedNumbers.add(payment.sequenceNumber());
            return false;
        }

        balance = newBalance;
        appliedNumbers.add(payment.sequenceNumber());
        return true;
    }

    /**
     * Проверяет, что проведённые платежи шли строго по номерам и ни один не отклонён.
     *
     * @return {@code true}, если журнал выглядит как 1, 2, 3 ... без пропусков и отказов
     */
    public boolean isStrictlyOrdered() {
        if (!rejectedNumbers.isEmpty()) {
            return false;
        }

        for (int position = 0; position < appliedNumbers.size(); position++) {
            int expectedNumber = position + 1;

            if (appliedNumbers.get(position) != expectedNumber) {
                return false;
            }
        }

        return true;
    }

    /**
     * Возвращает имя клиента.
     *
     * @return имя клиента, например {@code "Сидорова"}
     */
    public String getClientName() {
        return clientName;
    }

    /**
     * Возвращает текущий баланс счёта.
     *
     * @return баланс в рублях
     */
    public long getBalance() {
        return balance;
    }

    /**
     * Возвращает номера проведённых платежей в том порядке, в каком счёт их провёл.
     *
     * @return копия журнала, например {@code [1, 2, 3]}
     */
    public List<Integer> getAppliedNumbers() {
        return List.copyOf(appliedNumbers);
    }

    /**
     * Возвращает номера платежей, которые счёт отклонил из-за нехватки денег.
     *
     * @return копия списка, например {@code [5, 4]}
     */
    public List<Integer> getRejectedNumbers() {
        return List.copyOf(rejectedNumbers);
    }
}
