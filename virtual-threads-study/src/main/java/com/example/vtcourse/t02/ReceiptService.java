package com.example.vtcourse.t02;

import java.text.SimpleDateFormat;
import java.util.Date;

public class ReceiptService {

    public static final ThreadLocal<SimpleDateFormat> LEGACY_FORMAT =
            ThreadLocal.withInitial(() -> new SimpleDateFormat("dd.MM.yyyy"));

    String printDate(Date orderDate) {
        SimpleDateFormat format = LEGACY_FORMAT.get();
        return format.format(orderDate);
    }
}
