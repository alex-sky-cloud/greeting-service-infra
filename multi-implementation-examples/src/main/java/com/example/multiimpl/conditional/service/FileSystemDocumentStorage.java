package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.domain.Document;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Хранит каждый документ в отдельном файле {@code <id>.txt}.
 */
public class FileSystemDocumentStorage implements DocumentStorage {

    private final Path directory;

    /**
     * @param directory папка для файлов документов
     */
    public FileSystemDocumentStorage(Path directory) {
        this.directory = directory;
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
        try {
            Files.createDirectories(directory);
            Files.writeString(fileOf(document.id()), document.content());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Document load(String documentId) {
        try {
            return new Document(documentId, Files.readString(fileOf(documentId)));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param documentId идентификатор документа
     * @return путь к файлу документа
     */
    private Path fileOf(String documentId) {
        return directory.resolve(documentId + ".txt");
    }
}
