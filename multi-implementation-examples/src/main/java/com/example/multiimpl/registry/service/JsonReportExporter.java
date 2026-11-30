package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.ExportFormat;
import com.example.multiimpl.registry.domain.ExportedReport;
import com.example.multiimpl.registry.domain.SalesReport;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Выгрузка отчёта в JSON.
 */
@Component
public class JsonReportExporter implements ReportExporter {

    private static final String FILE_NAME = "sales.json";

    private static final String ROW_TEMPLATE = "{\"productCode\":\"%s\",\"quantity\":%d,\"revenue\":%s}";

    /**
     * {@inheritDoc}
     */
    @Override
    public ExportFormat format() {
        return ExportFormat.JSON;
    }

    /**
     * Пишет массив, в котором один объект на товар.
     */
    @Override
    public ExportedReport export(SalesReport report) {
        String content = report.rows().stream()
                .map(row -> ROW_TEMPLATE.formatted(row.productCode(), row.quantity(), row.revenue()))
                .collect(Collectors.joining(",", "[", "]"));

        return new ExportedReport(ExportFormat.JSON, FILE_NAME, content);
    }
}
