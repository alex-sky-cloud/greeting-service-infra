package com.example.multiimpl.conditional.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * Запрос на загрузку документа.
 *
 * @param fileName имя файла
 * @param content  текст документа
 */
public record UploadDocumentRequest(
        @NotBlank
        String fileName,

        @NotBlank
        String content) {
}
