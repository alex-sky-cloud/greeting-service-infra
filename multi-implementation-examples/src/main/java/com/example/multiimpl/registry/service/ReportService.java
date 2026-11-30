package com.example.multiimpl.registry.service;

import com.example.multiimpl.registry.domain.ExportFormat;
import com.example.multiimpl.registry.domain.ExportedReport;
import com.example.multiimpl.registry.domain.SalesReport;
import com.example.multiimpl.registry.domain.SalesRow;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Бизнес-логика отчётов: собирает данные о продажах и выгружает их в нужном формате.
 *
 * <p>Приём: в конструктор приходит готовый bean {@code Map<ExportFormat, ReportExporter>}
 * из {@code ReportExporterConfiguration}. Сервис не перебирает реализации и не содержит
 * {@code if} или {@code switch} по формату: он берёт реализацию из карты по ключу.
 */
@Service
public class ReportService {

    private static final List<SalesRow> SALES = List.of(
            new SalesRow("BOOK-1", 3, new BigDecimal("1500")),
            new SalesRow("PEN-7", 10, new BigDecimal("450")));

    private final Map<ExportFormat, ReportExporter> exportersByFormat;

    /**
     * @param exportersByFormat карта "формат → реализация". Ключ не {@code String}, поэтому Spring
     *                          не собирает карту из бинов сам, а внедряет единственный bean этого типа
     */
    public ReportService(Map<ExportFormat, ReportExporter> exportersByFormat) {
        this.exportersByFormat = exportersByFormat;
    }

    /**
     * Выгружает отчёт о продажах.
     *
     * @param format формат, который запросил клиент, например {@link ExportFormat#CSV}
     * @return готовый файл отчёта
     */
    public ExportedReport exportSales(ExportFormat format) {
        SalesReport report = new SalesReport(SALES);

        // Выбор реализации: берём выгрузчик из карты по формату
        ReportExporter exporter = exportersByFormat.get(format);

        return exporter.export(report);
    }

    /**
     * @return форматы, для которых в контейнере есть реализация
     */
    public List<ExportFormat> supportedFormats() {
        return exportersByFormat.keySet().stream()
                .sorted()
                .toList();
    }
}
