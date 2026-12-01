package com.example.multiimpl.registry.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Запрос на отправку уведомления.
 *
 * @param channel   канал, например {@link NotificationChannel#TELEGRAM}
 * @param recipient получатель, например {@code "anna@example.com"} или {@code "@anna"}
 * @param text      текст уведомления
 */
public record NotificationRequest(
        @NotNull
        NotificationChannel channel,

        @NotBlank
        String recipient,

        @NotBlank
        String text) {
}
