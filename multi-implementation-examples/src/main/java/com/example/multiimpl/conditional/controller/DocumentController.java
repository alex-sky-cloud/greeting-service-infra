package com.example.multiimpl.conditional.controller;

import com.example.multiimpl.conditional.domain.Document;
import com.example.multiimpl.conditional.domain.UploadDocumentRequest;
import com.example.multiimpl.conditional.service.DocumentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Принимает запросы на загрузку и чтение документов и передаёт их в сервис.
 */
@RestController
public class DocumentController {

    private final DocumentService documentService;

    /**
     * @param documentService сервис документов
     */
    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * @param request тело запроса, например {@code {"content":"hello"}}
     * @return сохранённый документ
     */
    @PostMapping("/api/documents")
    public Document upload(@Valid @RequestBody UploadDocumentRequest request) {
        return documentService.upload(request.content());
    }

    /**
     * @param documentId идентификатор документа
     * @return сохранённый документ
     */
    @GetMapping("/api/documents/{documentId}")
    public Document get(@PathVariable String documentId) {
        return documentService.get(documentId);
    }

    /**
     * @return имя хранилища, которое выбрал контейнер
     */
    @GetMapping("/api/documents/storage")
    public String storageName() {
        return documentService.storageName();
    }
}
