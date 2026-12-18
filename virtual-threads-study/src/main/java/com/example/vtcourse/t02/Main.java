package com.example.vtcourse.t02;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.concurrent.locks.ReentrantLock;

public class Main {

    static final long START = System.currentTimeMillis(); // момент старта, от него считаем время в логах

    // счёт: у каждого свой IBAN, свой lock и свой баланс
    static class Account {
        final String iban;                                // IBAN счёта, по нему задаём порядок захвата
        final ReentrantLock lock = new ReentrantLock();   // блокировка только этого счёта
        long balance;                                     // баланс, меняем только под lock

        Account(String iban, long balance) {
            this.iban = iban;       // запоминаем IBAN
            this.balance = balance; // начальный баланс
        }
    }

    // переводит amount со счёта from на счёт to
    static void transfer(Account from, Account to, long amount) {
        String name = Thread.currentThread().getName(); // имя потока для логов

        Account first;  // счёт, который берём первым
        Account second; // счёт, который берём вторым

        if (from.iban.compareTo(to.iban) < 0) {
            first = from; // IBAN счёта списания меньше по алфавиту, берём его первым
            second = to;
        } else {
            first = to;   // IBAN счёта зачисления меньше по алфавиту, берём его первым
            second = from;
        }

        first.lock.lock(); // захватываем первый счёт
        try {
            second.lock.lock(); // захватываем второй счёт
            try {
                System.out.println(elapsed() + " мс, " + name + ": взял " + first.iban + " и " + second.iban);

                Thread.sleep(200); // имитация записи перевода в базу, счета в это время заняты

                from.balance -= amount; // списываем
                to.balance += amount;   // зачисляем

                System.out.println(elapsed() + " мс, " + name + ": перевёл " + amount + " с " + from.iban + " на " + to.iban);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // восстанавливаем флаг прерывания
            } finally {
                second.lock.unlock(); // отпускаем второй счёт
            }
        } finally {
            first.lock.unlock(); // отпускаем первый счёт
        }
    }

    // сколько миллисекунд прошло от старта
    static long elapsed() {
        return System.currentTimeMillis() - START;
    }

    public static void main(String[] args) throws InterruptedException {
        var ivanov = new Account("BY20ALFA30120000000000000001", 1000);  // счёт Иванова
        var petrov = new Account("BY86BPSB30120000000000000002", 1000);  // счёт Петрова
        var sidorov = new Account("BY44MTBK30120000000000000003", 1000); // счёт Сидорова
        var shop = new Account("BY71PJCB30120000000000000004", 1000);    // счёт магазина

        // поток 1 и поток 2 работают с одними счетами Иванова и Петрова, но в разных направлениях
        Thread thread1 = Thread.ofPlatform().name("поток-1").start(() -> transfer(ivanov, petrov, 100));
        Thread thread2 = Thread.ofPlatform().name("поток-2").start(() -> transfer(petrov, ivanov, 300));

        // поток 3 работает со счетами Сидорова и магазина, они не пересекаются с первыми двумя
        Thread thread3 = Thread.ofPlatform().name("поток-3").start(() -> transfer(sidorov, shop, 500));

        thread1.join(); // ждём все переводы
        thread2.join();
        thread3.join();

        System.out.println("итог: Иванов = " + ivanov.balance + ", Петров = " + petrov.balance
                + ", Сидоров = " + sidorov.balance + ", магазин = " + shop.balance);
    }
}
