package com.example.multiimpl.supports;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Каждый калькулятор сам решает через {@code supports}, берётся ли он за посылку.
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
    void domesticCalculatorTakesParcelForHomeCountry() throws Exception {
        requestQuote(2, "RU")
                .andExpect(jsonPath("$.calculatorName").value("domestic"))
                .andExpect(jsonPath("$.price").value(100));
    }

    /**
     * 2 кг в DE: international, 2 × 400 = 800.
     */
    @Test
    void internationalCalculatorTakesParcelForOtherCountry() throws Exception {
        requestQuote(2, "DE")
                .andExpect(jsonPath("$.calculatorName").value("international"))
                .andExpect(jsonPath("$.price").value(800));
    }

    /**
     * 40 кг в RU: тяжёлую посылку берёт только freight, 40 × 120 = 4800.
     */
    @Test
    void freightCalculatorTakesHeavyParcel() throws Exception {
        requestQuote(40, "RU")
                .andExpect(jsonPath("$.calculatorName").value("freight"))
                .andExpect(jsonPath("$.price").value(4800));
    }

    /**
     * Отправляет запрос на расчёт доставки.
     *
     * @param weightKg           вес посылки
     * @param destinationCountry страна назначения
     * @return результат запроса для дальнейших проверок
     */
    private ResultActions requestQuote(int weightKg, String destinationCountry) throws Exception {
        String body = "{\"weightKg\": " + weightKg + ", \"destinationCountry\": \"" + destinationCountry + "\"}";

        return mockMvc.perform(post("/api/shipping/quotes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }
}
