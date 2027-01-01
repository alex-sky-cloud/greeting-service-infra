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

    /**
     * Номер счёта, с которого прошёл платёж.
     *
     * <ul>
     *     <li>{@code name = "account_id"} — колонка в таблице называется {@code account_id},
     *     поле Java называется {@code accountId};</li>
     *     <li>{@code nullable = false} — колонка {@code NOT NULL},
     *     строку без номера счёта Hibernate не сохранит.</li>
     * </ul>
     */
    @Column(name = "account_id", nullable = false)
    private long accountId;

    /**
     * Сумма платежа.
     *
     * <ul>
     *     <li>{@code nullable = false} — колонка {@code NOT NULL};</li>
     *     <li>{@code precision = 12} — в числе не больше 12 цифр всего, считая цифры после запятой;</li>
     *     <li>{@code scale = 2} — две цифры после запятой, как у денег.</li>
     * </ul>
     */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /**
     * Назначение платежа.
     *
     * <ul>
     *     <li>{@code nullable = false} — колонка {@code NOT NULL};</li>
     *     <li>{@code length = 120} — {@code VARCHAR(120)}, более длинную строку Hibernate не запишет.</li>
     * </ul>
     */
    @Column(nullable = false, length = 120)
    private String purpose;

    /**
     * Состояние платежа. {@code @Enumerated(EnumType.STRING)} пишет в колонку имя константы, например {@code COMPLETED}.
     *
     * <ul>
     *     <li>{@code nullable = false} — колонка {@code NOT NULL};</li>
     *     <li>{@code length = 20} — {@code VARCHAR(20)}, хватает для имён констант {@link PaymentStatus}.</li>
     * </ul>
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    /**
     * Время создания платежа. Тип {@code OffsetDateTime} выбран под колонку PostgreSQL {@code timestamp with time zone}.
     *
     * <ul>
     *     <li>колонка {@code created_at} в миграции {@code V3} имеет тип {@code timestamp with time zone}.
     *     Hibernate 6 сопоставляет такую колонку с {@code OffsetDateTime} или {@code Instant};</li>
     *     <li>{@code OffsetDateTime} хранит дату, время и смещение, например {@code 2026-12-01T10:15:00+03:00}
     *     из миграции {@code V4}. Это смещение уходит в JSON;</li>
     *     <li>{@code LocalDateTime} не подходит: у него нет смещения,
     *     Hibernate сопоставляет его с {@code timestamp without time zone};</li>
     *     <li>{@code Instant} тоже ляжет на {@code timestamptz}, но это только момент в UTC.
     *     В объекте не будет {@code +03:00}. Это смещение задаёт миграция Flyway {@code V4__seed_payments.sql}:
     *     seed — стартовые строки, которые Flyway вставляет в пустую таблицу {@code payments} после создания схемы.
     *     В {@code INSERT} стоит {@code timestamptz '2026-12-01 10:15:00+03'};</li>
     *     <li>{@code name = "created_at"} — колонка в таблице называется {@code created_at},
     *     поле Java называется {@code createdAt};</li>
     *     <li>{@code nullable = false} — колонка {@code NOT NULL}.</li>
     * </ul>
     */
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
     * @return {@code OffsetDateTime} со смещением, как в колонке {@code timestamp with time zone}
     */
    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
