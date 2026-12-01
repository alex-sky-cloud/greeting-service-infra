package com.example.multiimpl.conditional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Настройка {@code examples.storage.type=memory} из {@code application.yml}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InMemoryStorageTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Контейнер зарегистрировал хранилище в памяти.
     */
    @Test
    void containerRegistersMemoryStorage() throws Exception {
        mockMvc.perform(get("/api/documents/storage"))
                .andExpect(content().string("memory"));
    }
}
