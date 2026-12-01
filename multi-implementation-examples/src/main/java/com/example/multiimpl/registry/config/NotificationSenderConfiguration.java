package com.example.multiimpl.registry.config;

import com.example.multiimpl.registry.domain.NotificationChannel;
import com.example.multiimpl.registry.service.NotificationSender;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Собирает все реализации {@link NotificationSender} в карту "канал → реализация".
 */
@Configuration
public class NotificationSenderConfiguration {

    /**
     * Регистрирует bean {@code Map<NotificationChannel, NotificationSender>}.
     *
     * @param senders все bean типа {@link NotificationSender}; список передаёт контейнер
     * @return карта, в которой ключ — канал, значение — реализация этого канала
     */
    @Bean
    public Map<NotificationChannel, NotificationSender> notificationSenders(List<NotificationSender> senders) {
        Map<NotificationChannel, NotificationSender> sendersByChannel =
                new EnumMap<>(NotificationChannel.class);

        // Сборка множественной реализации: каждая реализация ложится в карту под своим каналом
        for (NotificationSender sender : senders) {
            sendersByChannel.put(sender.channel(), sender);
        }

        return sendersByChannel;
    }
}
