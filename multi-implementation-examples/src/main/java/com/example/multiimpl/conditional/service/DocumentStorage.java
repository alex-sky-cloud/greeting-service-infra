package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.domain.Document;
import java.util.Optional;

/**
 * Контракт хранилища документов. Реализации: {@link InMemoryDocumentStorage} и
 * {@link FileSystemDocumentStorage}.
 *
 * <p>Приём "выбор при старте": обе реализации помечены {@code @ConditionalOnProperty} с разными
 * значениями {@code examples.storage.type}. Spring проверяет условие ещё до создания bean
 * и регистрирует только одну реализацию. Поэтому в точке внедрения {@code DocumentStorage}
 * всегда ровно один кандидат.
 */
public interface DocumentStorage {

    /**
     * @return имя хранилища, например {@code "memory"}
     */
    String storageName();

    /**
     * Сохраняет документ.
     *
     * @param document документ с уже назначенным идентификатором
     */
    void save(Document document);

    /**
     * Ищет документ.
     *
     * @param documentId идентификатор
     * @return документ или пустой {@link Optional}
     */
    Optional<Document> findById(String documentId);
}
