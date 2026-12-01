package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.domain.Document;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Хранит документы в памяти приложения.
 */
public class InMemoryDocumentStorage implements DocumentStorage {

    private final Map<String, Document> documentsById = new ConcurrentHashMap<>();

    /**
     * {@inheritDoc}
     */
    @Override
    public String storageName() {
        return "memory";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void save(Document document) {
        documentsById.put(document.id(), document);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Document load(String documentId) {
        return documentsById.get(documentId);
    }
}
