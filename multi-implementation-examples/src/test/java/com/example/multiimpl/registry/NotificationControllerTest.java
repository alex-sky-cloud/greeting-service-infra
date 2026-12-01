package com.example.multiimpl.registry;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Сервис берёт реализацию из карты, которую собрала конфигурация.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Канал EMAIL обслуживает {@code EmailNotificationSender}.
     */
    @Test
    void emailChannelIsServedByEmailSender() throws Exception {
        mockMvc.perform(post("/api/notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"EMAIL\",\"recipient\":\"anna@example.com\",\"text\":\"hi\"}"))
                .andExpect(content().string("email to anna@example.com: hi"));
    }

    /**
     * Канал TELEGRAM обслуживает {@code TelegramNotificationSender}.
     */
    @Test
    void telegramChannelIsServedByTelegramSender() throws Exception {
        mockMvc.perform(post("/api/notifications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel\":\"TELEGRAM\",\"recipient\":\"@anna\",\"text\":\"hi\"}"))
                .andExpect(content().string("telegram to @anna: hi"));
    }
}
