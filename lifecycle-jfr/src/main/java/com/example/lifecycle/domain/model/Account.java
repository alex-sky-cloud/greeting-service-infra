package com.example.lifecycle.domain.model;

import java.math.BigDecimal;

/**
 * Строка таблицы {@code lifecycle_jfr.accounts}, прочитанная через {@code JdbcTemplate}.
 *
 * <ul>
 *     <li>почему здесь {@code record}, а не {@code @Entity}:
 *         <ul>
 *             <li>счёт читает {@code JdbcAccountRepository}: он сам пишет SQL и сам собирает объект из {@code ResultSet},
 *             поэтому JPA и Hibernate этот класс не видят;</li>
 *             <li>{@code record} неизменяем: поля {@code private final}, конструктор и методы доступа Java создаёт сама;</li>
 *             <li>сделать {@code record} сущностью JPA нельзя: {@code record} всегда {@code final}, у него нет конструктора
 *             без аргументов, а поля нельзя изменить после создания;</li>
 *             <li>спецификация Jakarta Persistence требует обратного: «The entity class must not be final» и «The entity class must have a no-arg constructor»;</li>
 *             <li>пример настоящей сущности — {@link com.example.lifecycle.domain.entity.Payment}.</li>
 *         </ul>
 *     </li>
 *     <li>почему {@code public}: модель создаёт репозиторий из пакета {@code repository.jdbc}, а читает сервис из пакета
 *     {@code service.impl}; без {@code public} класс был бы виден только внутри пакета {@code domain.model}.</li>
 * </ul>
 *
 * @param id        номер счёта, например {@code 1}
 * @param ownerName имя владельца, например {@code Ann Smith}
 * @param balance   остаток на счёте, например {@code 1000.00}
 */
public record Account(long id, String ownerName, BigDecimal balance) {
}
