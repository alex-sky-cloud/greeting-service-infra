package com.example.multiimpl.conditional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Настройка {@code examples.storage.type=filesystem}: контейнер регистрирует файловое хранилище.
 */
@SpringBootTest(properties = {
        "examples.storage.type=filesystem",
        "examples.storage.directory=build/test-documents"
})
@AutoConfigureMockMvc
class FileSystemStorageTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * Контейнер зарегистрировал файловое хранилище.
     */
    @Test
    void containerRegistersFileSystemStorage() throws Exception {
        mockMvc.perform(get("/api/documents/storage"))
                .andExpect(content().string("filesystem"));
    }

    /**
     * Документ сохраняется в файл и читается обратно.
     */
    @Test
    void savesAndLoadsDocument() throws Exception {
        String uploadResponse = mockMvc.perform(post("/api/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hello\"}"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String documentId = JsonPath.read(uploadResponse, "$.id");

        mockMvc.perform(get("/api/documents/" + documentId))
                .andExpect(jsonPath("$.content").value("hello"));
    }
}
