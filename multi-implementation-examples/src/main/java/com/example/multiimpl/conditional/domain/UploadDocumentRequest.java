package com.example.multiimpl.conditional.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * Запрос на загрузку документа.
 *
 * @param content текст документа
 */
public record UploadDocumentRequest(
        @NotBlank
        String content) {
}
