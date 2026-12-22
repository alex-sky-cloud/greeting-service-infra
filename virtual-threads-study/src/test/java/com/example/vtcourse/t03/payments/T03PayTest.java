package com.example.vtcourse.t03.payments;

import com.example.vtcourse.t03.payments.domain.Account;
import com.example.vtcourse.t03.payments.ledger.PaymentLedger;
import com.example.vtcourse.t03.payments.service.T03PaymentService;

import com.example.vtcourse.common.NamedVirtualThreads;
import com.example.vtcourse.common.PinnedEvents;
import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import jdk.jfr.consumer.RecordedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 03.1. Условие: {@code docs/virtual-threads-course/03-locks-pinning-tasks.md}. */
@DisplayName("Задача 03.1. Платежи по счетам клиентов")
class T03PayTest {

    private static final long PAYMENT = 100;

    private static final long ONE_ACCOUNT_BALANCE = 500;

    private static final int PAYMENTS_FROM_ONE_ACCOUNT = 10;

    private static final int ACCOUNTS = 200;

    private static final long RICH_BALANCE = 1_000;

    private static final Duration MANY_ACCOUNTS_SLOWEST = Duration.ofSeconds(3);

    @Test
    @DisplayName("10 платежей по 100 со счёта с балансом 500: проходят 5, баланс 0, по счёту пишут по очереди")
    void oneAccount() throws Exception {
        PaymentLedger ledger = new PaymentLedger();
        T03PaymentService service = new T03PaymentService(ledger);
        Account account = new Account("RU-1", ONE_ACCOUNT_BALANCE);
        List<Future<Boolean>> answers = new ArrayList<>();

        try (ExecutorService executor = NamedVirtualThreads.executor("pay-")) {
            for (int number = 1; number <= PAYMENTS_FROM_ONE_ACCOUNT; number++) {
                answers.add(executor.submit(new PayTask(service, account, PAYMENT)));
            }
        }

        assertThat(countPaid(answers)).isEqualTo(ONE_ACCOUNT_BALANCE / PAYMENT);
        assertThat(account.balance()).isZero();
        assertThat(ledger.records()).hasSize((int) (ONE_ACCOUNT_BALANCE / PAYMENT));
        assertThat(ledger.statsFor("RU-1").maxInFlight()).as("записей по счёту RU-1 одновременно").isEqualTo(1);
    }

    @Test
    @DisplayName("200 платежей по 200 разным счетам идут параллельно, быстрее 3 секунд и без закрепления носителей")
    void manyAccounts() throws Exception {
        PaymentLedger ledger = new PaymentLedger();
        T03PaymentService service = new T03PaymentService(ledger);
        List<Account> accounts = openAccounts();
        List<Future<Boolean>> answers = new ArrayList<>();

        List<RecordedEvent> pinned = PinnedEvents.during(() -> {
            Timed<Integer> run = Timing.measure(() -> payFromEach(service, accounts, answers));

            assertThat(run.took()).as("время 200 платежей по разным счетам").isLessThan(MANY_ACCOUNTS_SLOWEST);
        });

        assertThat(countPaid(answers)).isEqualTo(ACCOUNTS);
        assertThat(accounts).allSatisfy(account -> assertThat(account.balance()).isEqualTo(RICH_BALANCE - PAYMENT));
        assertThat(ledger.overall().maxInFlight()).as("записей в таблицу операций одновременно").isGreaterThan(1);
        assertThat(pinned).as("событий jdk.VirtualThreadPinned").isEmpty();
    }

    private static List<Account> openAccounts() {
        List<Account> accounts = new ArrayList<>();
        for (int number = 1; number <= ACCOUNTS; number++) {
            accounts.add(new Account("RU-" + number, RICH_BALANCE));
        }
        return accounts;
    }

    private static int payFromEach(T03PaymentService service, List<Account> accounts, List<Future<Boolean>> answers) {
        try (ExecutorService executor = NamedVirtualThreads.executor("pay-")) {
            for (Account account : accounts) {
                answers.add(executor.submit(new PayTask(service, account, PAYMENT)));
            }
        }
        return answers.size();
    }

    private static final class PayTask implements Callable<Boolean> {

        private final T03PaymentService service;

        private final Account account;

        private final long amount;

        private PayTask(T03PaymentService service, Account account, long amount) {
            this.service = service;
            this.account = account;
            this.amount = amount;
        }

        @Override
        public Boolean call() throws Exception {
            return service.pay(account, amount);
        }
    }

    private static int countPaid(List<Future<Boolean>> answers) throws Exception {
        int paid = 0;
        for (Future<Boolean> answer : answers) {
            if (answer.get()) {
                paid++;
            }
        }
        return paid;
    }
}
