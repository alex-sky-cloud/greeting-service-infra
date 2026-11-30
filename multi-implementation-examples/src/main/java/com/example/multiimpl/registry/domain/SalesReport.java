package com.example.multiimpl.registry.domain;

import java.util.List;

/**
 * Данные отчёта о продажах. Отчёт не знает, в каком формате его выгрузят.
 *
 * @param rows строки отчёта
 */
public record SalesReport(List<SalesRow> rows) {
}
