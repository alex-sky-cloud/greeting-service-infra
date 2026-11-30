package com.example.multiimpl.conditional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.multiimpl.conditional.service.DocumentStorage;
import com.example.multiimpl.conditional.service.FileSystemDocumentStorage;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Настройка {@code examples.storage.type=filesystem}: контейнер выбирает другую реализацию,
 * а код сервиса и контроллера остаётся тем же.
 */
@SpringBootTest(properties = {
        "examples.storage.type=filesystem",
        "examples.storage.directory=target/test-documents"
})
@AutoConfigureMockMvc
class FileSystemStorageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    /**
     * В контейнере ровно один bean {@link DocumentStorage}, и это {@link FileSystemDocumentStorage}.
     */
    @Test
    void containerRegistersOnlyFileSystemStorage() throws Exception {
        assertThat(applicationContext.getBeansOfType(DocumentStorage.class))
                .hasSize(1)
                .allSatisfy((beanName, storage) -> assertThat(storage).isInstanceOf(FileSystemDocumentStorage.class));

        mockMvc.perform(get("/api/documents/storage"))
                .andExpect(content().string("filesystem"));
    }

    /**
     * Документ сохраняется в файл и читается обратно.
     */
    @Test
    void savesAndReadsDocumentFromFile() throws Exception {
        String uploadResponse = mockMvc.perform(post("/api/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName": "contract.txt", "content": "first line\\nsecond line"}
                                """))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String documentId = JsonPath.read(uploadResponse, "$.id");

        mockMvc.perform(get("/api/documents/" + documentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("contract.txt"))
                .andExpect(jsonPath("$.content").value("first line\nsecond line"));
    }
}
