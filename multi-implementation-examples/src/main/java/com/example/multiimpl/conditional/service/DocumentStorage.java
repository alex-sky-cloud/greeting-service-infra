package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.domain.Document;

/**
 * Контракт хранилища документов. Реализации: {@link InMemoryDocumentStorage},
 * {@link FileSystemDocumentStorage}.
 */
public interface DocumentStorage {

    /**
     * @return имя хранилища, например {@code "memory"}
     */
    String storageName();

    /**
     * @param document документ для сохранения
     */
    void save(Document document);

    /**
     * @param documentId идентификатор документа
     * @return сохранённый документ
     */
    Document load(String documentId);
}
