package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.ExportFormat;
import com.example.multiimpl.registry.domain.ExportedReport;
import com.example.multiimpl.registry.domain.SalesReport;
import com.example.multiimpl.registry.domain.SalesRow;
import org.springframework.stereotype.Component;

/**
 * Выгрузка отчёта в CSV.
 */
@Component
public class CsvReportExporter implements ReportExporter {

    private static final String FILE_NAME = "sales.csv";

    private static final String HEADER = "productCode,quantity,revenue\n";

    /**
     * {@inheritDoc}
     */
    @Override
    public ExportFormat format() {
        return ExportFormat.CSV;
    }

    /**
     * Пишет заголовок и по одной строке на товар.
     */
    @Override
    public ExportedReport export(SalesReport report) {
        StringBuilder content = new StringBuilder(HEADER);

        for (SalesRow row : report.rows()) {
            content.append(row.productCode())
                    .append(',')
                    .append(row.quantity())
                    .append(',')
                    .append(row.revenue())
                    .append('\n');
        }

        return new ExportedReport(ExportFormat.CSV, FILE_NAME, content.toString());
    }
}
