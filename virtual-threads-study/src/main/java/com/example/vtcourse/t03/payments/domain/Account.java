package com.example.vtcourse.t03.payments.domain;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Счёт клиента в памяти сервиса платежей. На один IBAN в сервисе ровно один объект {@code Account}.
 * Класс не потокобезопасен: от одновременных списаний его защищает решение задачи 03.1.
 */
public class Account {

    private final String iban;

    private long balance;

    public Account(String iban, long balance) {
        this.iban = iban;
        this.balance = balance;
    }

    public String iban() {
        return iban;
    }

    public long balance() {
        return balance;
    }

    public void withdraw(long amount) {
        balance -= amount;
    }
}
