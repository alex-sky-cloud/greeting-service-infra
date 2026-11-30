package com.example.multiimpl.registry.domain;

/**
 * Готовый файл отчёта.
 *
 * @param format   формат файла
 * @param fileName имя файла, например {@code "sales.csv"}
 * @param content  содержимое файла
 */
public record ExportedReport(ExportFormat format, String fileName, String content) {
}
