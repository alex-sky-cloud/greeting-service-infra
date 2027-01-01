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
 *     <li>сервис переносит поля в DTO внутри транзакции, поэтому JSON собирается из готовых значений;</li>
 *     <li>поле {@code createdAt} имеет тип {@code OffsetDateTime}, как {@link Payment#createdAt}:
 *     колонка в PostgreSQL — {@code timestamp with time zone}, в JSON остаётся смещение, например {@code +03:00}.</li>
 * </ul>
 *
 * @param id        номер платежа
 * @param amount    сумма
 * @param purpose   назначение
 * @param status    состояние
 * @param createdAt время создания платежа, {@code OffsetDateTime} со смещением из колонки {@code timestamptz}
 */
public record PaymentResponse(long id, BigDecimal amount, String purpose, PaymentStatus status, OffsetDateTime createdAt) {
}
