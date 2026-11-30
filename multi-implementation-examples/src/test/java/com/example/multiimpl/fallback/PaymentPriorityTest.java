package com.example.multiimpl.fallback;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Приоритет шлюзов меняется только настройкой: классы реализаций не трогаются.
 */
@SpringBootTest(properties = "examples.payment.gateway-priority=bank-transfer,stripe,paypal")
@AutoConfigureMockMvc
class PaymentPriorityTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Первым в настройке стоит bank-transfer, поэтому платёж проводит он.
     */
    @Test
    void firstConfiguredGatewayProcessesPayment() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": "order-45", "amount": 300}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gatewayName").value("bank-transfer"));
    }
}
