package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.NotificationChannel;
import org.springframework.stereotype.Component;

/**
 * Отправляет уведомление письмом.
 */
@Component
public class EmailNotificationSender implements NotificationSender {

    /**
     * {@inheritDoc}
     */
    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String send(String recipient, String text) {
        return "email to " + recipient + ": " + text;
    }
}
