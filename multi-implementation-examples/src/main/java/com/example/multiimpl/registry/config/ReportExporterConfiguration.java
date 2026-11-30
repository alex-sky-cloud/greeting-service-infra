package com.example.multiimpl.registry.config;

import com.example.multiimpl.registry.domain.ExportFormat;
import com.example.multiimpl.registry.service.ReportExporter;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Собирает все реализации {@link ReportExporter} в один bean {@code Map<ExportFormat, ReportExporter>}.
 *
 * <p>Сервис получает уже готовую карту и не строит её сам. Чтобы добавить новый формат,
 * достаточно добавить значение в {@link ExportFormat} и новый {@code @Component}:
 * эта конфигурация и сервис не меняются.
 */
@Configuration
public class ReportExporterConfiguration {

    /**
     * Регистрирует карту "формат → реализация".
     *
     * <p>Spring сам передаёт в параметр все bean типа {@link ReportExporter}.
     * Ключ каждой реализации метод берёт из {@link ReportExporter#format()}.
     *
     * @param exporters все реализации {@link ReportExporter}, которые нашёл контейнер
     * @return неизменяемая карта, в которой у каждого формата ровно одна реализация
     * @throws IllegalStateException если у формата две реализации или нет ни одной;
     *                               ошибка всплывает при старте приложения, а не на первом запросе
     */
    @Bean
    public Map<ExportFormat, ReportExporter> reportExportersByFormat(List<ReportExporter> exporters) {
        // Выбор реализации заранее: каждую реализацию кладём в EnumMap под ключом, который она сама сообщила
        Map<ExportFormat, ReportExporter> exportersByFormat = exporters.stream()
                .collect(Collectors.toMap(
                        ReportExporter::format,
                        Function.identity(),
                        ReportExporterConfiguration::rejectDuplicate,
                        () -> new EnumMap<>(ExportFormat.class)));

        Set<ExportFormat> allFormats = EnumSet.allOf(ExportFormat.class);

        // Каждый формат из enum должен иметь реализацию, тогда сервис никогда не получит null из карты
        if (exportersByFormat.keySet().equals(allFormats)) {
            return Map.copyOf(exportersByFormat);
        }

        throw new IllegalStateException("Every ExportFormat needs a ReportExporter. Implemented: "
                + exportersByFormat.keySet() + ", required: " + allFormats);
    }

    /**
     * Функция слияния для {@link Collectors#toMap}: две реализации с одним ключом считаются ошибкой.
     *
     * @param existing  реализация, которая уже лежит в карте
     * @param duplicate вторая реализация с тем же форматом
     * @return ничего не возвращает, всегда бросает исключение
     */
    private static ReportExporter rejectDuplicate(ReportExporter existing, ReportExporter duplicate) {
        throw new IllegalStateException("Two exporters for format " + existing.format() + ": "
                + existing.getClass().getSimpleName() + " and " + duplicate.getClass().getSimpleName());
    }
}
