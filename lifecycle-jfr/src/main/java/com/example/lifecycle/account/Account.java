package com.example.lifecycle.account;

import java.math.BigDecimal;

/**
 * Строка счёта из таблицы {@code lifecycle_jfr.accounts}.
 *
 * <ul>
 *     <li>{@code id} — номер счёта, его передают в {@code GET /accounts/{id}};</li>
 *     <li>{@code ownerName} — имя владельца из seed-миграции;</li>
 *     <li>{@code balance} — остаток в рублях.</li>
 * </ul>
 *
 * @param id        номер счёта
 * @param ownerName владелец
 * @param balance   остаток
 */
public record Account(long id, String ownerName, BigDecimal balance) {
}
