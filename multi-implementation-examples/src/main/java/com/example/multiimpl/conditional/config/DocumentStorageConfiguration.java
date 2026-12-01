package com.example.multiimpl.conditional.config;

import com.example.multiimpl.conditional.service.DocumentStorage;
import com.example.multiimpl.conditional.service.FileSystemDocumentStorage;
import com.example.multiimpl.conditional.service.InMemoryDocumentStorage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Регистрирует одну реализацию {@link DocumentStorage} по настройке {@code examples.storage.type}.
 */
@Configuration
public class DocumentStorageConfiguration {

    /**
     * Срабатывает при {@code examples.storage.type=memory} и при отсутствии настройки.
     *
     * @return хранилище в памяти
     */
    @Bean
    @ConditionalOnProperty(prefix = "examples.storage", name = "type", havingValue = "memory", matchIfMissing = true)
    public DocumentStorage inMemoryDocumentStorage() {
        // Выбор реализации: контейнер вызывает этот метод, только если условие выполнено
        return new InMemoryDocumentStorage();
    }

    /**
     * Срабатывает при {@code examples.storage.type=filesystem}.
     *
     * @param storageProperties настройки с папкой для файлов
     * @return файловое хранилище
     */
    @Bean
    @ConditionalOnProperty(prefix = "examples.storage", name = "type", havingValue = "filesystem")
    public DocumentStorage fileSystemDocumentStorage(StorageProperties storageProperties) {
        // Выбор реализации: контейнер вызывает этот метод, только если условие выполнено
        return new FileSystemDocumentStorage(storageProperties.directory());
    }
}
