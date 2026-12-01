package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.NotificationChannel;
import org.springframework.stereotype.Component;

/**
 * Отправляет уведомление в Viber.
 */
@Component
public class ViberNotificationSender implements NotificationSender {

    /**
     * {@inheritDoc}
     */
    @Override
    public NotificationChannel channel() {
        return NotificationChannel.VIBER;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String send(String recipient, String text) {
        return "viber to " + recipient + ": " + text;
    }
}
