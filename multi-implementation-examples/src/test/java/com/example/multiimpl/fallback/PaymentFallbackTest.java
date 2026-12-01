package com.example.multiimpl.fallback;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Шлюз stripe недоступен: сервис переходит к следующему шлюзу списка.
 */
@SpringBootTest(properties = "examples.payment.unavailable-gateways=stripe")
@AutoConfigureMockMvc
class PaymentFallbackTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Платёж проводит paypal.
     */
    @Test
    void nextGatewayProcessesPayment() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"order-43\",\"amount\":990}"))
                .andExpect(jsonPath("$.gatewayName").value("paypal"));
    }
}
