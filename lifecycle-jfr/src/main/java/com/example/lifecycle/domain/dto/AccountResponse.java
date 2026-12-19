package com.example.lifecycle.domain.dto;

import com.example.lifecycle.domain.model.Account;

import java.math.BigDecimal;

/**
 * Ответ {@code GET /accounts/{id}}.
 *
 * <ul>
 *     <li>DTO отделяет формат JSON от модели {@link Account}: колонку в таблице можно переименовать,
 *     а JSON клиента останется прежним;</li>
 *     <li>{@code record} подходит для DTO: объект только переносит данные и не меняется после создания.</li>
 * </ul>
 *
 * @param id        номер счёта
 * @param ownerName владелец
 * @param balance   остаток
 */
public record AccountResponse(long id, String ownerName, BigDecimal balance) {

    /**
     * Переносит поля модели счёта в ответ.
     *
     * @param account счёт из {@code JdbcAccountRepository}
     * @return ответ для JSON
     */
    public static AccountResponse from(Account account) {
        return new AccountResponse(account.id(), account.ownerName(), account.balance());
    }
}
