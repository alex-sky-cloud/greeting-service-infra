package com.example.vtcourse.t03.demos.accountmonitor;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

public class AccountMonitorDemo {

    private static final int ACCOUNT_COUNT = 100;

    private static final int SAME_ACCOUNT_PAYMENTS = 10;

    private static final long START_BALANCE = 1_000;

    private static final long PAYMENT_AMOUNT = 100;

    private static final long DB_WRITE_MILLIS = 100;

    static class Account {

        final String iban;

        long balance;

        Account(String iban, long balance) {
            this.iban = iban;
            this.balance = balance;
        }
    }

    static void pay(Account account, long amount) throws InterruptedException {
        // монитор этого счёта: другой платёж по этому же счёту ждёт здесь
        synchronized (account) {
            if (account.balance < amount) {
                return;
            }

            // запись операции в базу, монитор счёта в это время занят
            Thread.sleep(DB_WRITE_MILLIS);

            account.balance -= amount;
        }
    }

    static long runPayments(List<Account> targets) {
        long started = System.currentTimeMillis();

        // каждый платёж выполняет свой виртуальный поток
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Account account : targets) {
                executor.submit(() -> {
                    pay(account, PAYMENT_AMOUNT);
                    return null;
                });
            }
        }

        return System.currentTimeMillis() - started;
    }

    static List<Account> differentAccounts() {
        List<Account> accounts = new ArrayList<>();

        for (int index = 0; index < ACCOUNT_COUNT; index++) {
            accounts.add(new Account("BY00ACC" + index, START_BALANCE));
        }

        return accounts;
    }

    static List<Account> sameAccount() {
        Account account = new Account("BY00ACC0", START_BALANCE);
        List<Account> targets = new ArrayList<>();

        for (int index = 0; index < SAME_ACCOUNT_PAYMENTS; index++) {
            targets.add(account);
        }

        return targets;
    }

    public static void main(String[] args) throws Exception {
        Path file = Files.createTempFile("pinned", ".jfr");

        long differentMillis;
        long sameMillis;

        // запись JFR внутри программы: считаем события jdk.VirtualThreadPinned
        try (Recording recording = new Recording()) {
            recording.enable("jdk.VirtualThreadPinned").withThreshold(Duration.ZERO);
            recording.start();

            differentMillis = runPayments(differentAccounts());
            sameMillis = runPayments(sameAccount());

            recording.stop();
            recording.dump(file);
        }

        long pinnedEvents = RecordingFile.readAllEvents(file).size();
        Files.deleteIfExists(file);

        System.out.println("100 платежей по 100 разным счетам: " + differentMillis + " ms");
        System.out.println("10 платежей по одному счёту: " + sameMillis + " ms");
        System.out.println("событий jdk.VirtualThreadPinned: " + pinnedEvents);
    }
}
