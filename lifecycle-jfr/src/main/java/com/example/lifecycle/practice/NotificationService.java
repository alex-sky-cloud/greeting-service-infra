package com.example.lifecycle.practice;

import com.example.lifecycle.jfr.BeanSteps;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Отправка чека из конспекта шага 9.
 *
 * <p>{@code AsyncAnnotationBeanPostProcessor} оборачивает bean из‑за {@code @Async}.</p>
 */
@Service
public class NotificationService {

    /**
     * Вызов уходит в фоновый поток, ответ клиенту не ждёт отправку.
     *
     * @param orderId номер заказа
     */
    @Async
    public void sendReceiptAsync(String orderId) {
        BeanSteps.commit("notificationService", getClass(), "sendReceiptAsync",
                "orderId=" + orderId
                        + " thread=" + Thread.currentThread().getName());
    }
}
