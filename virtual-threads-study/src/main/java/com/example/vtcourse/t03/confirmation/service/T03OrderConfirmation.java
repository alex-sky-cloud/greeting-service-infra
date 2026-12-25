package com.example.vtcourse.t03.confirmation.service;

import com.example.vtcourse.t03.confirmation.journal.OrderJournal;
import com.example.vtcourse.t03.confirmation.mail.MailSender;

import com.example.vtcourse.common.Todo;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Тема 03. Практика: задача 4.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/03-locks-pinning-tasks.md}.
 */
public class T03OrderConfirmation {

    private final OrderJournal journal;

    private final MailSender mail;

    private int lastNumber;

    ReentrantLock lock = new ReentrantLock();

    public T03OrderConfirmation(OrderJournal journal, MailSender mail) {
        this.journal = journal;
        this.mail = mail;
    }

    /**
     * Задача 4. Номер подтверждения, строка в журнале и письмо клиенту.
     */
    public int confirm(String orderId) throws InterruptedException {
        int confirmNumber = 0;
        lock.lock();
            try {

                StringBuilder builder = new StringBuilder();
                confirmNumber = ++lastNumber;
                String order = builder.append(lastNumber)
                        .append(":")
                        .append(" ")
                        .append(orderId).toString();

                journal.append(order);

            }finally {
                lock.unlock();
            }

        mail.send(orderId, confirmNumber);

        return confirmNumber;
    }
}
