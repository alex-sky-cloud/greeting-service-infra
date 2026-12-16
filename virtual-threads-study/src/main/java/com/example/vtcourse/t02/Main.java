package com.example.vtcourse.t02;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;

public class Main {

    public static void main(String[] args) throws InterruptedException {
        ReceiptService receipts = new ReceiptService();

        Date firstOrderDate = new GregorianCalendar(2024, Calendar.JANUARY, 15).getTime();
        Date secondOrderDate = new GregorianCalendar(2024, Calendar.DECEMBER, 31).getTime();

        Thread first = Thread.startVirtualThread(() -> {
            String text = receipts.printDate(firstOrderDate);
            System.out.println(text);
        });

        Thread second = Thread.startVirtualThread(() -> {
            String text = receipts.printDate(secondOrderDate);
            System.out.println(text);
        });

        SimpleDateFormat simpleDateFormat = ReceiptService.LEGACY_FORMAT.get();
        first.join();
        System.out.println(simpleDateFormat);
        second.join();
        SimpleDateFormat simpleDateFormat1 = ReceiptService.LEGACY_FORMAT.get();
        System.out.println(simpleDateFormat1);
    }
}
