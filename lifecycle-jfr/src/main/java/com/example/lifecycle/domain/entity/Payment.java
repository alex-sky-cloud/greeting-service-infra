package com.example.lifecycle.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Сущность JPA: строка таблицы {@code lifecycle_jfr.payments}.
 *
 * <ul>
 *     <li>почему это обычный класс, а не {@code record}:
 *         <ul>
 *             <li>Hibernate создаёт объект через конструктор без аргументов и затем заполняет поля из строки таблицы;</li>
 *             <li>для ленивой загрузки Hibernate создаёт подкласс сущности, поэтому класс и его методы не должны быть
 *             {@code final};</li>
 *             <li>{@code record} всегда {@code final} и не имеет конструктора без аргументов, поэтому сущностью быть не может.</li>
 *         </ul>
 *     </li>
 *     <li>почему поле {@code accountId}, а не связь {@code @ManyToOne Account}:
 *         <ul>
 *             <li>счёт в проекте читает {@code JdbcTemplate}, и {@link com.example.lifecycle.domain.model.Account} не является
 *             сущностью JPA;</li>
 *             <li>связь в базе всё равно есть: внешний ключ {@code payments.account_id → accounts.id} из миграции {@code V3}.</li>
 *         </ul>
 *     </li>
 *     <li>схему таблицы создаёт Flyway;</li>
 *     <li>Hibernate при старте только сверяет поля этого класса с колонками таблицы:
 *     так задано {@code spring.jpa.hibernate.ddl-auto: validate}.</li>
 * </ul>
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private long accountId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 120)
    private String purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    /**
     * Конструктор без аргументов для Hibernate.
     *
     * <ul>
     *     <li>{@code protected}: Hibernate его видит, а прикладной код не создаёт пустой платёж случайно;</li>
     *     <li>спецификация Jakarta Persistence разрешает {@code public} или {@code protected}.</li>
     * </ul>
     */
    protected Payment() {
    }

    /**
     * Возвращает номер платежа, который выдала база через {@code generated always as identity}.
     *
     * @return номер платежа
     */
    public Long getId() {
        return id;
    }

    /**
     * Возвращает номер счёта, с которого прошёл платёж.
     *
     * @return номер счёта
     */
    public long getAccountId() {
        return accountId;
    }

    /**
     * Возвращает сумму платежа.
     *
     * @return сумма, например {@code 120.00}
     */
    public BigDecimal getAmount() {
        return amount;
    }

    /**
     * Возвращает назначение платежа.
     *
     * @return назначение, например {@code Mobile top-up}
     */
    public String getPurpose() {
        return purpose;
    }

    /**
     * Возвращает состояние платежа.
     *
     * @return состояние
     */
    public PaymentStatus getStatus() {
        return status;
    }

    /**
     * Возвращает время создания платежа.
     *
     * @return время с часовым поясом
     */
    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
