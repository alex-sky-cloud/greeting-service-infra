package com.example.multiimpl.conditional.controller;

import com.example.multiimpl.conditional.domain.Document;
import com.example.multiimpl.conditional.domain.UploadDocumentRequest;
import com.example.multiimpl.conditional.service.DocumentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-вход примера {@code conditional}. Контроллер не знает, где лежат документы.
 */
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;

    /**
     * @param documentService сервис документов
     */
    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * Загружает документ.
     *
     * @param request тело запроса, например {@code {"fileName":"contract.txt","content":"text"}}
     * @return сохранённый документ
     */
    @PostMapping
    public Document upload(@Valid @RequestBody UploadDocumentRequest request) {
        return documentService.upload(request);
    }

    /**
     * @param documentId идентификатор документа
     * @return документ
     */
    @GetMapping("/{documentId}")
    public Document get(@PathVariable String documentId) {
        return documentService.get(documentId);
    }

    /**
     * @return имя хранилища, которое выбрал контейнер при старте
     */
    @GetMapping("/storage")
    public String storage() {
        return documentService.storageName();
    }
}
