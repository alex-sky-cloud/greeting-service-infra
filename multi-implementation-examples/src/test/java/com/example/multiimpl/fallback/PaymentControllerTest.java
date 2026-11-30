package com.example.multiimpl.fallback;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
 * Все шлюзы доступны: платёж проводит первый шлюз из {@code examples.payment.gateway-priority}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PaymentControllerTest {

    private static final String PAYMENT_JSON = """
            {"orderId": "order-42", "amount": 1500}
            """;

    @Autowired
    private MockMvc mockMvc;

    /**
     * Сервис выстроил шлюзы в порядке из {@code examples.payment.gateway-priority}.
     */
    @Test
    void gatewaysFollowConfiguredPriority() throws Exception {
        mockMvc.perform(get("/api/payments/gateways"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("stripe"))
                .andExpect(jsonPath("$[1]").value("paypal"))
                .andExpect(jsonPath("$[2]").value("bank-transfer"));
    }

    /**
     * Основной шлюз доступен, поэтому сервис не переходит к резервным.
     */
    @Test
    void firstGatewayProcessesPayment() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PAYMENT_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gatewayName").value("stripe"))
                .andExpect(jsonPath("$.skippedGateways").isEmpty());
    }
}
