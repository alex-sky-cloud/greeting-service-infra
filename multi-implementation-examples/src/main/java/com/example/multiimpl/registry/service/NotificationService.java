package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.NotificationRequest;
import com.example.multiimpl.registry.domain.NotificationChannel;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Отправляет уведомление по выбранному каналу. Карту реализаций сервис получает готовой
 * из {@code NotificationSenderConfiguration}.
 */
@Service
public class NotificationService {

    private final Map<NotificationChannel, NotificationSender> sendersByChannel;

    /**
     * @param sendersByChannel bean-карта из {@code NotificationSenderConfiguration}
     */
    public NotificationService(Map<NotificationChannel, NotificationSender> sendersByChannel) {
        this.sendersByChannel = sendersByChannel;
    }

    /**
     * @param request канал, получатель и текст
     * @return описание отправки
     */
    public String send(NotificationRequest request) {
        // Использование множественной реализации: берём реализацию из карты по каналу
        NotificationSender sender = sendersByChannel.get(request.channel());

        return sender.send(request.recipient(), request.text());
    }
}
