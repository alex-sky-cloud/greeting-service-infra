package com.example.multiimpl.registry.domain;

/**
 * Канал отправки уведомления. Каждое значение — ключ в {@code Map<NotificationChannel, NotificationSender>}.
 */
public enum NotificationChannel {

    EMAIL,

    TELEGRAM,

    VIBER
}
