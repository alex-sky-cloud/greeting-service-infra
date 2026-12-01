package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.NotificationChannel;

/**
 * Контракт отправки уведомления. Реализации: {@link EmailNotificationSender},
 * {@link TelegramNotificationSender}, {@link ViberNotificationSender}.
 */
public interface NotificationSender {

    /**
     * @return канал этой реализации; по нему конфигурация кладёт реализацию в карту
     */
    NotificationChannel channel();

    /**
     * @param recipient получатель
     * @param text      текст уведомления
     * @return описание отправки
     */
    String send(String recipient, String text);
}
