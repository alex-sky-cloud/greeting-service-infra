package com.example.lifecycle.domain.entity;

/**
 * Состояние платежа.
 *
 * <ul>
 *     <li>в таблице {@code payments} хранится имя константы, например {@code COMPLETED}:
 *     так задано {@code @Enumerated(EnumType.STRING)} в {@link Payment};</li>
 *     <li>порядковый номер константы в базу не пишется, поэтому новую константу можно добавить в любое место.</li>
 * </ul>
 */
public enum PaymentStatus {

    /**
     * Банк провёл платёж.
     */
    COMPLETED,

    /**
     * Платёж ждёт подтверждения.
     */
    PENDING,

    /**
     * Банк отклонил платёж.
     */
    DECLINED
}
