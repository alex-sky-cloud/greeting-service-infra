package com.example.vtcourse.t03.confirmation.mail;

import com.example.vtcourse.common.CallStats;
import com.example.vtcourse.common.Slow;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Отправка письма клиенту по SMTP. Одно письмо блокирует поток на 300 мс.
 * Почтовый сервер принимает много писем одновременно.
 */
public class MailSender {

    private static final long SEND_MILLIS = 300;

    private final CallStats stats = new CallStats();

    private final List<String> sent = new CopyOnWriteArrayList<>();

    public void send(String orderId, int confirmationNumber) throws InterruptedException {
        Slow.call(stats, SEND_MILLIS);
        sent.add(orderId + ": подтверждение " + confirmationNumber);
    }

    /** Отправленные письма, например {@code "order-7: подтверждение 3"}. */
    public List<String> sent() {
        return List.copyOf(sent);
    }

    public CallStats stats() {
        return stats;
    }
}
