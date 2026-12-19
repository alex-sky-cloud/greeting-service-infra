package com.example.lifecycle.domain.dto;

import com.example.lifecycle.domain.entity.Payment;
import com.example.lifecycle.domain.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Один платёж в ответе {@code GET /accounts/{id}/payments}.
 *
 * <ul>
 *     <li>контроллер не отдаёт сущность {@link Payment} наружу: при {@code spring.jpa.open-in-view: false}
 *     сущность вне транзакции уже отсоединена от Hibernate, и ленивые поля прочитать нельзя;</li>
 *     <li>сервис переносит поля в DTO внутри транзакции, поэтому JSON собирается из готовых значений.</li>
 * </ul>
 *
 * @param id        номер платежа
 * @param amount    сумма
 * @param purpose   назначение
 * @param status    состояние
 * @param createdAt время создания
 */
public record PaymentResponse(long id, BigDecimal amount, String purpose, PaymentStatus status, OffsetDateTime createdAt) {

    /**
     * Переносит поля сущности в ответ.
     *
     * @param payment сущность из {@code PaymentRepository}
     * @return ответ для JSON
     */
    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getAmount(),
                payment.getPurpose(),
                payment.getStatus(),
                payment.getCreatedAt());
    }
}
