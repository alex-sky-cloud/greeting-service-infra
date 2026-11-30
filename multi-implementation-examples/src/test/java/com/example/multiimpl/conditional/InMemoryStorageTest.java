package com.example.multiimpl.conditional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.multiimpl.conditional.service.DocumentStorage;
import com.example.multiimpl.conditional.service.InMemoryDocumentStorage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Настройка {@code examples.storage.type=memory} из {@code application.yml}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class InMemoryStorageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    /**
     * В контейнере ровно один bean {@link DocumentStorage}, и это {@link InMemoryDocumentStorage}.
     */
    @Test
    void containerRegistersOnlyMemoryStorage() throws Exception {
        assertThat(applicationContext.getBeansOfType(DocumentStorage.class))
                .hasSize(1)
                .allSatisfy((beanName, storage) -> assertThat(storage).isInstanceOf(InMemoryDocumentStorage.class));

        mockMvc.perform(get("/api/documents/storage"))
                .andExpect(status().isOk())
                .andExpect(content().string("memory"));
    }
}
