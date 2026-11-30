package com.example.multiimpl.conditional.service;

import com.example.multiimpl.conditional.domain.Document;
import com.example.multiimpl.conditional.domain.DocumentNotFoundException;
import com.example.multiimpl.conditional.domain.UploadDocumentRequest;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Бизнес-логика документов.
 *
 * <p>Сервис зависит от одного {@link DocumentStorage}, а не от списка. Выбор между
 * {@link InMemoryDocumentStorage} и {@link FileSystemDocumentStorage} уже сделал
 * IoC-контейнер при старте по настройке {@code examples.storage.type}.
 */
@Service
public class DocumentService {

    private final DocumentStorage documentStorage;

    /**
     * @param documentStorage единственная зарегистрированная реализация хранилища
     */
    public DocumentService(DocumentStorage documentStorage) {
        // Выбор реализации произошёл при старте: в контейнере только один bean DocumentStorage
        this.documentStorage = documentStorage;
    }

    /**
     * Сохраняет новый документ.
     *
     * @param request имя файла и текст
     * @return сохранённый документ с идентификатором
     */
    public Document upload(UploadDocumentRequest request) {
        Document document = new Document(UUID.randomUUID().toString(), request.fileName(), request.content());
        documentStorage.save(document);

        return document;
    }

    /**
     * Возвращает документ по идентификатору.
     *
     * @param documentId идентификатор
     * @return документ
     * @throws DocumentNotFoundException если документа нет
     */
    public Document get(String documentId) {
        return documentStorage.findById(documentId)
                .orElseThrow(() -> new DocumentNotFoundException(documentId));
    }

    /**
     * @return имя хранилища, которое выбрал контейнер, например {@code "memory"}
     */
    public String storageName() {
        return documentStorage.storageName();
    }
}
