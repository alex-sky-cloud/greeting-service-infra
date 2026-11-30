package com.example.multiimpl.conditional.controller;

import com.example.multiimpl.conditional.domain.DocumentNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Превращает ошибки примера {@code conditional} в HTTP-ответы. Действует только для
 * {@link DocumentController}.
 */
@RestControllerAdvice(assignableTypes = DocumentController.class)
public class DocumentExceptionHandler {

    /**
     * @param exception документа нет
     * @return ответ {@code 404 Not Found}
     */
    @ExceptionHandler(DocumentNotFoundException.class)
    public ProblemDetail handleNotFound(DocumentNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }
}
