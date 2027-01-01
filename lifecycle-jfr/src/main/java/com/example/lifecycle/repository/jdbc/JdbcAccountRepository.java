package com.example.lifecycle.repository.jdbc;

import com.example.lifecycle.jfr.bean.BeanStepEvent;

import com.example.lifecycle.domain.model.Account;
import com.example.lifecycle.jfr.bean.BeanSteps;
import com.example.lifecycle.repository.AccountRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Реализация {@link AccountRepository} на {@code JdbcTemplate}.
 *
 * <ul>
 *     <li>SQL и сборку {@link Account} из {@code ResultSet} пишет разработчик;</li>
 *     <li>{@code JdbcTemplate} берёт соединение из Hikari {@code DataSource}, а внутри транзакции сервиса — соединение
 *     этой транзакции;</li>
     *     <li>{@code @Repository} включает {@code PersistenceExceptionTranslationPostProcessor}:
     *     {@code PersistenceExceptionTranslationPostProcessor.postProcessAfterInitialization()}
     *     оборачивает этот класс в proxy;</li>
 *     <li>сам репозиторий транзакцию не открывает: её открывает proxy {@code AccountServiceImpl.findById()}.</li>
 * </ul>
 */
@Repository
public class JdbcAccountRepository implements AccountRepository {

    private static final String FIND_BY_ID_SQL = "select id, owner_name, balance from accounts where id = ?";

    private static final RowMapper<Account> ACCOUNT_ROW = (resultSet, rowNumber) -> new Account(
            resultSet.getLong("id"),
            resultSet.getString("owner_name"),
            resultSet.getBigDecimal("balance"));

    private final JdbcTemplate jdbc;

    /**
     * Сохраняет {@code JdbcTemplate} и создаёт объект {@code BeanStepEvent} для конструктора.
     *
     * @param jdbc bean {@code jdbcTemplate} из {@code JdbcTemplateAutoConfiguration}
     */
    public JdbcAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        BeanSteps.commit("jdbcAccountRepository", getClass(), "constructor", "jdbcTemplate injected");
    }

    /**
     * Ищет счёт по номеру.
     *
     * <ul>
     *     <li>запрос в консоли PostgreSQL для счёта {@code 1};</li>
     *     <li>схему {@code lifecycle_jfr} приложение задаёт параметром {@code currentSchema} в URL,
     *     поэтому в коде таблица записана без схемы:</li>
     * </ul>
     * <pre>{@code
     * select id, owner_name, balance
     * from lifecycle_jfr.accounts
     * where id = 1;
     * }</pre>
     * <ul>
     *     <li>запрос возвращает одну строку счёта по первичному ключу;</li>
     *     <li>пустой результат превращается в {@code Optional.empty()}, и сервис отвечает HTTP 404.</li>
     * </ul>
     *
     * @param id номер счёта
     * @return счёт или пусто
     */
    @Override
    public Optional<Account> findById(long id) {
        // query всегда возвращает список, даже для первичного ключа.
        // В списке ноль строк или одна, поэтому берём findFirst.
        List<Account> rows = jdbc.query(FIND_BY_ID_SQL, ACCOUNT_ROW, id);
        return rows.stream().findFirst();
    }
}
