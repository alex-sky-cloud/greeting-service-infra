package com.example.lifecycle.domain.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Ответ {@code GET /accounts/{id}/payments}: платежи счёта и сумма проведённых.
 *
 * @param accountId      номер счёта
 * @param completedTotal сумма платежей в состоянии {@code COMPLETED}
 * @param payments       платежи, новые сверху
 */
public record AccountPaymentsResponse(long accountId, BigDecimal completedTotal, List<PaymentResponse> payments) {
}
