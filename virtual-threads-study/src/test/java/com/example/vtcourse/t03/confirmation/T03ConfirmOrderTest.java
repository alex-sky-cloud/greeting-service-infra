package com.example.vtcourse.t03.confirmation;

import com.example.vtcourse.t03.confirmation.journal.OrderJournal;
import com.example.vtcourse.t03.confirmation.mail.MailSender;
import com.example.vtcourse.t03.confirmation.service.T03OrderConfirmation;

import com.example.vtcourse.common.Timed;
import com.example.vtcourse.common.Timing;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Задача 03.4. Условие: {@code docs/virtual-threads-course/03-locks-pinning-tasks.md}. */
@DisplayName("Задача 03.4. Подтверждение заказа и письмо клиенту")
class T03ConfirmOrderTest {

    private static final int ORDERS = 50;

    private static final Duration ALL_ORDERS_SLOWEST = Duration.ofSeconds(3);

    private static final String NUMBER_SEPARATOR = ": ";

    @Test
    @DisplayName("50 заказов сразу: номера 1…50 без повторов, журнал по порядку, письма уходят параллельно")
    void fiftyOrders() throws Exception {
        OrderJournal journal = new OrderJournal();
        MailSender mail = new MailSender();
        T03OrderConfirmation confirmation = new T03OrderConfirmation(journal, mail);
        List<Future<Integer>> answers = new ArrayList<>();

        Timed<Integer> run = Timing.measure(() -> confirmAll(confirmation, answers));

        assertThat(numbersFrom(answers)).containsExactlyInAnyOrderElementsOf(expectedNumbers());
        assertThat(numbersInJournal(journal)).as("номера в журнале по порядку").containsExactlyElementsOf(expectedNumbers());
        assertThat(journal.stats().maxInFlight()).as("записей в журнал одновременно").isEqualTo(1);
        assertThat(mail.sent()).hasSize(ORDERS);
        assertThat(mail.stats().maxInFlight()).as("писем одновременно").isGreaterThan(1);
        assertThat(run.took()).as("время 50 подтверждений").isLessThan(ALL_ORDERS_SLOWEST);
    }

    private static int confirmAll(T03OrderConfirmation confirmation, List<Future<Integer>> answers) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int number = 1; number <= ORDERS; number++) {
                String orderId = "order-" + number;
                answers.add(executor.submit(() -> confirmation.confirm(orderId)));
            }
        }
        return answers.size();
    }

    private static List<Integer> numbersFrom(List<Future<Integer>> answers) throws Exception {
        List<Integer> numbers = new ArrayList<>();
        for (Future<Integer> answer : answers) {
            numbers.add(answer.get());
        }
        return numbers;
    }

    private static List<Integer> numbersInJournal(OrderJournal journal) {
        List<Integer> numbers = new ArrayList<>();
        for (String line : journal.lines()) {
            int separator = line.indexOf(NUMBER_SEPARATOR);
            numbers.add(Integer.parseInt(line.substring(0, separator)));
        }
        return numbers;
    }

    private static List<Integer> expectedNumbers() {
        List<Integer> numbers = new ArrayList<>();
        for (int number = 1; number <= ORDERS; number++) {
            numbers.add(number);
        }
        return numbers;
    }
}
