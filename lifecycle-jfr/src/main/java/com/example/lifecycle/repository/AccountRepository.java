package com.example.lifecycle.repository;

import com.example.lifecycle.domain.model.Account;

import java.util.Optional;

/**
 * Доступ к счетам. Сервис зависит от этого интерфейса, а не от способа чтения из базы.
 *
 * <ul>
 *     <li>реализация — {@link com.example.lifecycle.repository.jdbc.JdbcAccountRepository} на {@code JdbcTemplate}:
 *     SQL пишет разработчик;</li>
 *     <li>для сравнения платежи читает {@link PaymentRepository}: его реализацию создаёт Spring Data;</li>
 *     <li>в тесте сервиса сюда можно подставить заглушку без базы данных.</li>
 * </ul>
 */
public interface AccountRepository {

    /**
     * Ищет счёт по номеру.
     *
     * <ul>
     *     <li>запрос в консоли PostgreSQL для счёта {@code 1}:</li>
     * </ul>
     * <pre>{@code
     * select id, owner_name, balance
     * from lifecycle_jfr.accounts
     * where id = 1;
     * }</pre>
     * <ul>
     *     <li>запрос возвращает одну строку счёта или ни одной, если счёта с таким номером нет.</li>
     * </ul>
     *
     * @param id номер счёта, например {@code 1}
     * @return счёт или {@code Optional.empty()}
     */
    Optional<Account> findById(long id);
}
