package com.example.lifecycle.account;

import com.example.lifecycle.jfr.BeanSteps;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Один HTTP-вход: чтение счёта.
 *
 * <ul>
 *     <li>{@code GET /accounts/{id}} — единственный endpoint модуля;</li>
 *     <li>запрос обрабатывает виртуальный поток Tomcat, потому что включён {@code spring.threads.virtual.enabled};</li>
 *     <li>сервис открывает транзакцию и ходит в PostgreSQL.</li>
 * </ul>
 */
@RestController
public class AccountController {

    private final AccountService accounts;

    /**
     * Сохраняет сервис. Сюда Spring подставляет уже прокси {@code AccountService}.
     *
     * @param accounts сервис счетов
     */
    public AccountController(AccountService accounts) {
        this.accounts = accounts;
        BeanSteps.commit("accountController", getClass(), "constructor",
                "AccountService type=" + accounts.getClass().getSimpleName());
    }

    /**
     * Возвращает счёт по номеру.
     *
     * @param id номер из пути, например {@code 1}
     * @return строка счёта
     */
    @GetMapping("/accounts/{id}")
    public Account getById(@PathVariable long id) {
        // Tomcat отдал запрос виртуальному потоку обработчика.
        return accounts.findById(id);
    }
}
