package com.example.multiimpl.generics;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Каждое событие получает только свой bean-список обработчиков.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Создание заказа вызывает два обработчика {@code OrderCreated}.
     */
    @Test
    void createdEventGoesToCreatedHandlers() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerEmail\":\"anna@example.com\",\"productCode\":\"BOOK-1\",\"quantity\":2}"))
                .andExpect(content().json("[\"stock reserved: BOOK-1 x2\",\"confirmation sent to anna@example.com\"]"));
    }

    /**
     * Отмена заказа вызывает один обработчик {@code OrderCancelled}.
     */
    @Test
    void cancelledEventGoesToCancelledHandlers() throws Exception {
        mockMvc.perform(post("/api/orders/order-7/cancellation").param("reason", "out of stock"))
                .andExpect(content().json("[\"stock released for order-7 (out of stock)\"]"));
    }
}
