package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.ExportFormat;
import com.example.multiimpl.registry.domain.ExportedReport;
import com.example.multiimpl.registry.domain.SalesReport;
import com.example.multiimpl.registry.domain.SalesRow;
import org.springframework.stereotype.Component;

/**
 * Выгрузка отчёта в таблицу Markdown.
 */
@Component
public class MarkdownReportExporter implements ReportExporter {

    private static final String FILE_NAME = "sales.md";

    private static final String HEADER = """
            | Product | Quantity | Revenue |
            |---|---|---|
            """;

    /**
     * {@inheritDoc}
     */
    @Override
    public ExportFormat format() {
        return ExportFormat.MARKDOWN;
    }

    /**
     * Пишет шапку таблицы и по одной строке таблицы на товар.
     */
    @Override
    public ExportedReport export(SalesReport report) {
        StringBuilder content = new StringBuilder(HEADER);

        for (SalesRow row : report.rows()) {
            content.append("| ")
                    .append(row.productCode())
                    .append(" | ")
                    .append(row.quantity())
                    .append(" | ")
                    .append(row.revenue())
                    .append(" |\n");
        }

        return new ExportedReport(ExportFormat.MARKDOWN, FILE_NAME, content.toString());
    }
}
