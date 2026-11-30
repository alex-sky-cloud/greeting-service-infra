package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.config.StorageProperties;
import com.example.multiimpl.conditional.domain.Document;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Хранит каждый документ в отдельном файле {@code <id>.txt}. Первая строка файла — имя
 * документа, остальное — его текст.
 *
 * <p>Условие: {@code examples.storage.type=filesystem}. Без этой настройки Spring не создаёт
 * bean, и класс не участвует во внедрении.
 */
@Component
@ConditionalOnProperty(prefix = "examples.storage", name = "type", havingValue = "filesystem")
public class FileSystemDocumentStorage implements DocumentStorage {

    private static final String FILE_EXTENSION = ".txt";

    private static final String LINE_SEPARATOR = "\n";

    private final Path directory;

    /**
     * Создаёт каталог хранилища, если его ещё нет.
     *
     * @param storageProperties настройки с каталогом {@code examples.storage.directory}
     */
    public FileSystemDocumentStorage(StorageProperties storageProperties) {
        this.directory = storageProperties.directory();

        try {
            Files.createDirectories(directory);
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot create storage directory " + directory, exception);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String storageName() {
        return "filesystem";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void save(Document document) {
        String fileContent = document.fileName() + LINE_SEPARATOR + document.content();

        try {
            Files.writeString(fileOf(document.id()), fileContent, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot save document " + document.id(), exception);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Document> findById(String documentId) {
        Path file = fileOf(documentId);

        if (Files.notExists(file)) {
            return Optional.empty();
        }

        try {
            String fileContent = Files.readString(file, StandardCharsets.UTF_8);
            int separatorIndex = fileContent.indexOf(LINE_SEPARATOR);
            String fileName = fileContent.substring(0, separatorIndex);
            String content = fileContent.substring(separatorIndex + LINE_SEPARATOR.length());

            return Optional.of(new Document(documentId, fileName, content));
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot read document " + documentId, exception);
        }
    }

    /**
     * @param documentId идентификатор документа
     * @return путь к файлу документа
     */
    private Path fileOf(String documentId) {
        return directory.resolve(documentId + FILE_EXTENSION);
    }
}
