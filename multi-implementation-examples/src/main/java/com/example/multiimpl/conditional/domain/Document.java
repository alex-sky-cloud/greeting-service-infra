package com.example.multiimpl.conditional.domain;

/**
 * Сохранённый документ.
 *
 * @param id       идентификатор, например {@code "3f2c..."}
 * @param fileName имя файла, например {@code "contract.txt"}
 * @param content  текст документа
 */
public record Document(String id, String fileName, String content) {
}
