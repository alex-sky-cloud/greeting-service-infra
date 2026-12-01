package com.example.multiimpl.registry.controller;

import com.example.multiimpl.registry.domain.NotificationRequest;
import com.example.multiimpl.registry.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Принимает запрос на отправку уведомления и передаёт его в сервис.
 */
@RestController
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * @param notificationService сервис уведомлений
     */
    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * @param request тело запроса, например {@code {"channel":"TELEGRAM","recipient":"@anna","text":"hi"}}
     * @return описание отправки
     */
    @PostMapping("/api/notifications")
    public String send(@Valid @RequestBody NotificationRequest request) {
        return notificationService.send(request);
    }
}
