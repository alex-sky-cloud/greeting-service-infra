package com.example.multiimpl.conditional.domain;

/**
 * Документа с таким идентификатором нет в хранилище.
 */
public class DocumentNotFoundException extends RuntimeException {

    /**
     * @param documentId идентификатор, который искали
     */
    public DocumentNotFoundException(String documentId) {
        super("Document not found: " + documentId);
    }
}
