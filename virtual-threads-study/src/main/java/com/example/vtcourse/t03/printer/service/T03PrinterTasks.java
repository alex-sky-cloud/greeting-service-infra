package com.example.vtcourse.t03.printer.service;

import com.example.vtcourse.t03.printer.domain.ReceiptPrinter;

import com.example.vtcourse.common.Todo;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Тема 03. Практика: задача 3.
 * Условия: {@code virtual-threads-study/docs/virtual-threads-course/03-locks-pinning-tasks.md}.
 */
public class T03PrinterTasks {

    private final ReceiptPrinter printer;
    private final ReentrantLock lock = new ReentrantLock();

    public T03PrinterTasks(ReceiptPrinter printer) {
        this.printer = printer;
    }

    /**
     * Задача 3. Печать чека, если принтер освободился быстро.
     */
    public String printReceipt(String receiptId) throws InterruptedException {

        if(lock.tryLock(100, TimeUnit.MILLISECONDS)) {
            try {
                printer.print(receiptId);

            } finally {
                lock.unlock();
            }
        } else {
            return "принтер занят: " + receiptId;
        }

        return "напечатан: " + receiptId;
    }
}
