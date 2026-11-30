package com.example.multiimpl.generics;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Контейнер разложил обработчики по спискам по generic-типу события.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * На создание заказа сработали только два обработчика {@code OrderCreated}.
     * Обработчики независимы, поэтому тест не проверяет порядок их вызова.
     */
    @Test
    void createdEventGoesOnlyToCreatedHandlers() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerEmail": "anna@example.com", "productCode": "BOOK-1", "quantity": 2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actions", containsInAnyOrder(
                        "stock reserved: BOOK-1 x2",
                        "confirmation sent to anna@example.com")));
    }

    /**
     * На отмену сработал только обработчик {@code OrderCancelled} из {@code @Bean}-метода.
     */
    @Test
    void cancelledEventGoesOnlyToCancelledHandlers() throws Exception {
        mockMvc.perform(post("/api/orders/order-7/cancellation").param("reason", "out of stock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actions", hasSize(1)))
                .andExpect(jsonPath("$.actions[0]").value("stock released for order-7 (out of stock)"));
    }
}
