package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.ExportFormat;
import com.example.multiimpl.registry.domain.ExportedReport;
import com.example.multiimpl.registry.domain.SalesReport;

/**
 * Контракт выгрузки отчёта. У контракта несколько реализаций: {@link CsvReportExporter},
 * {@link JsonReportExporter}, {@link MarkdownReportExporter}.
 *
 * <p>Реализация сама сообщает свой ключ через {@link #format()}. По этому ключу
 * {@code ReportExporterConfiguration} кладёт реализацию в {@code Map<ExportFormat, ReportExporter>}.
 */
public interface ReportExporter {

    /**
     * @return формат, который выгружает эта реализация; ключ в карте реализаций
     */
    ExportFormat format();

    /**
     * Превращает данные отчёта в файл своего формата.
     *
     * @param report данные отчёта
     * @return готовый файл
     */
    ExportedReport export(SalesReport report);
}
