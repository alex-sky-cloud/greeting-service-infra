package com.example.multiimpl.supports;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Сервис берёт первый калькулятор из списка конфигурации, который ответил {@code supports == true}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ShippingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * 2 кг в RU: domestic, 2 × 50 = 100.
     */
    @Test
    void domesticCalculatorTakesParcelForRussia() throws Exception {
        requestQuote("{\"weightKg\":2,\"destinationCountry\":\"RU\"}")
                .andExpect(jsonPath("$.calculatorName").value("domestic"))
                .andExpect(jsonPath("$.price").value(100));
    }

    /**
     * 2 кг в DE: international, 2 × 400 = 800.
     */
    @Test
    void internationalCalculatorTakesParcelForOtherCountry() throws Exception {
        requestQuote("{\"weightKg\":2,\"destinationCountry\":\"DE\"}")
                .andExpect(jsonPath("$.calculatorName").value("international"))
                .andExpect(jsonPath("$.price").value(800));
    }

    /**
     * 40 кг в RU: freight стоит в списке первым, 40 × 120 = 4800.
     */
    @Test
    void freightCalculatorTakesHeavyParcel() throws Exception {
        requestQuote("{\"weightKg\":40,\"destinationCountry\":\"RU\"}")
                .andExpect(jsonPath("$.calculatorName").value("freight"))
                .andExpect(jsonPath("$.price").value(4800));
    }

    /**
     * @param body тело запроса с посылкой
     * @return результат запроса для проверок
     */
    private ResultActions requestQuote(String body) throws Exception {
        return mockMvc.perform(post("/api/shipping/quotes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
