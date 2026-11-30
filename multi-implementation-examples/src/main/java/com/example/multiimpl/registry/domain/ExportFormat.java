package com.example.multiimpl.registry.domain;

/**
 * Формат, в котором клиент хочет получить отчёт.
 *
 * <p>Каждое значение — ключ в {@code Map<ExportFormat, ReportExporter>}. Для каждого значения
 * должна существовать ровно одна реализация {@code ReportExporter}.
 */
public enum ExportFormat {

    /**
     * Таблица со значениями через запятую.
     */
    CSV,

    /**
     * Массив JSON-объектов.
     */
    JSON,

    /**
     * Таблица Markdown.
     */
    MARKDOWN
}
