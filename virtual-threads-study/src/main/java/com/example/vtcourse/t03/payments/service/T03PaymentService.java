package com.example.vtcourse.t03.payments.service;

import com.example.vtcourse.t03.payments.domain.Account;
import com.example.vtcourse.t03.payments.ledger.PaymentLedger;

import com.example.vtcourse.common.Todo;

/**
 * Тема 03. Практика: задача 1.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/03-locks-pinning-tasks.md}.
 */
public class T03PaymentService {

    private final PaymentLedger ledger;

    public T03PaymentService(PaymentLedger ledger) {
        this.ledger = ledger;
    }

    /** Задача 1. Списание со счёта клиента. */
    public boolean pay(Account account, long amount) throws InterruptedException {

        synchronized (account) {
            long balance = account.balance();
            if (balance < amount) {
                return false;
            }
            ledger.record(account.iban(), amount);
            account.withdraw(amount);
            return true;
        }
    }
}
