package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.NotificationChannel;
import org.springframework.stereotype.Component;

/**
 * Отправляет уведомление в Telegram.
 */
@Component
public class TelegramNotificationSender implements NotificationSender {

    /**
     * {@inheritDoc}
     */
    @Override
    public NotificationChannel channel() {
        return NotificationChannel.TELEGRAM;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String send(String recipient, String text) {
        return "telegram to " + recipient + ": " + text;
    }
}
