package com.example.lifecycle.account;

import com.example.lifecycle.jfr.BeanSteps;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Читает счета через {@code JdbcTemplate} и общий {@code DataSource}.
 *
 * <ul>
 *     <li>конструктор получает {@code JdbcTemplate}, который Spring собрал из Hikari {@code DataSource};</li>
 *     <li>SQL выполняется в транзакции вызывающего {@link AccountService#findById(long)};</li>
 *     <li>сам репозиторий {@code @Transactional} не открывает.</li>
 * </ul>
 */
@Repository
public class AccountRepository {

    private final JdbcTemplate jdbc;

    /**
     * Сохраняет {@code JdbcTemplate} и пишет шаг конструктора в JFR.
     *
     * @param jdbc шаблон JDBC, бин {@code jdbcTemplate}
     */
    public AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        BeanSteps.commit("accountRepository", getClass(), "constructor", "jdbcTemplate injected");
    }

    /**
     * Ищет счёт по номеру.
     *
     * <ul>
     *     <li>запрос идёт в схему {@code lifecycle_jfr};</li>
     *     <li>пустой список превращается в {@code Optional.empty()}.</li>
     * </ul>
     *
     * @param id номер счёта
     * @return счёт или пусто
     */
    public Optional<Account> findById(long id) {
        List<Account> rows = jdbc.query(
                "select id, owner_name, balance from accounts where id = ?",
                (resultSet, rowNum) -> new Account(
                        resultSet.getLong("id"),
                        resultSet.getString("owner_name"),
                        resultSet.getBigDecimal("balance")),
                id);
        return rows.stream().findFirst();
    }
}
