package com.example.multiimpl.fallback;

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
 * Основной шлюз stripe недоступен: сервис переходит к следующему шлюзу из {@code examples.payment.gateway-priority}.
 */
@SpringBootTest(properties = "examples.payment.unavailable-gateways=stripe")
@AutoConfigureMockMvc
class PaymentFallbackTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Платёж проводит paypal, а stripe попадает в список пропущенных.
     */
    @Test
    void nextGatewayProcessesPaymentWhenFirstIsUnavailable() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": "order-43", "amount": 990}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gatewayName").value("paypal"))
                .andExpect(jsonPath("$.skippedGateways[0]").value("stripe"));
    }
}
