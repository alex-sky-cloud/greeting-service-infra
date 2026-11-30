package com.example.multiimpl.fallback;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Недоступны все три шлюза.
 */
@SpringBootTest(properties = "examples.payment.unavailable-gateways=stripe,paypal,bank-transfer")
@AutoConfigureMockMvc
class PaymentAllUnavailableTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Сервис перебрал все шлюзы и вернул 503.
     */
    @Test
    void returnsServiceUnavailableWhenAllGatewaysFail() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": "order-44", "amount": 10}
                                """))
                .andExpect(status().isServiceUnavailable());
    }
}
