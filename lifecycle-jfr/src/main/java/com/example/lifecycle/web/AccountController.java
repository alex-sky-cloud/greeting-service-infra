package com.example.lifecycle.web;

import com.example.lifecycle.jfr.bean.BeanStepEvent;

import com.example.lifecycle.domain.dto.AccountResponse;
import com.example.lifecycle.jfr.bean.BeanSteps;
import com.example.lifecycle.service.AccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-вход для счетов.
 *
 * <ul>
 *     <li>{@code GET /accounts/{id}} — счёт, прочитанный через {@code JdbcTemplate};</li>
 *     <li>запрос обрабатывает виртуальный поток Tomcat, потому что включён {@code spring.threads.virtual.enabled};</li>
 *     <li>контроллер зависит от интерфейса {@link AccountService}, а Spring подставляет proxy реализации.</li>
 * </ul>
 */
@RestController
@RequestMapping("/accounts")
public class AccountController {

    private final AccountService accounts;

    /**
     * Сохраняет сервис и создаёт объект {@code BeanStepEvent}: в конструктор пришёл proxy {@code AccountServiceImpl$$SpringCGLIB$$0}.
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
     * @return счёт
     */
    @GetMapping("/{id}")
    public AccountResponse getById(@PathVariable long id) {
        return accounts.findById(id);
    }
}
