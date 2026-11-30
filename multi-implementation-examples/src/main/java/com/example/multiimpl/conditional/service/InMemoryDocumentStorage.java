package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.domain.Document;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Хранит документы в памяти процесса.
 *
 * <p>Условие: {@code examples.storage.type=memory}. {@code matchIfMissing = true} делает эту
 * реализацию выбором по умолчанию, если настройка не задана.
 */
@Component
@ConditionalOnProperty(prefix = "examples.storage", name = "type", havingValue = "memory", matchIfMissing = true)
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
    public Optional<Document> findById(String documentId) {
        return Optional.ofNullable(documentsById.get(documentId));
    }
}
