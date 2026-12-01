package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.domain.Document;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Загружает и читает документы. Единственную реализацию хранилища сервис получает
 * из {@code DocumentStorageConfiguration}.
 */
@Service
public class DocumentService {

    private final DocumentStorage documentStorage;

    /**
     * @param documentStorage реализация, которую зарегистрировала конфигурация
     */
    public DocumentService(DocumentStorage documentStorage) {
        this.documentStorage = documentStorage;
    }

    /**
     * @param content текст документа
     * @return сохранённый документ с новым идентификатором
     */
    public Document upload(String content) {
        Document document = new Document(UUID.randomUUID().toString(), content);

        // Использование реализации: сервис не знает, память это или файлы
        documentStorage.save(document);

        return document;
    }

    /**
     * @param documentId идентификатор документа
     * @return сохранённый документ
     */
    public Document get(String documentId) {
        return documentStorage.load(documentId);
    }

    /**
     * @return имя хранилища, которое выбрал контейнер
     */
    public String storageName() {
        return documentStorage.storageName();
    }
}
