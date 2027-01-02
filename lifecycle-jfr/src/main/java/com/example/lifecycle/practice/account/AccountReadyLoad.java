package com.example.lifecycle.practice.account;

import com.example.lifecycle.domain.dto.AccountResponse;
import com.example.lifecycle.jfr.bean.BeanSteps;
import com.example.lifecycle.service.AccountService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Правильный путь шага 4 и шаг 10: загрузка счёта после того, как контекст готов.
 *
 * <ul>
 *     <li>вызов идёт в {@link AccountService} из контейнера, то есть в proxy;</li>
 *     <li>транзакция открывается.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "lifecycle.practice.constructor-load", havingValue = "ready")
public class AccountReadyLoad {

    private final AccountService accountService;

    /**
     * Сохраняет сервис. Это уже proxy: runner и слушатели создаются после шага 9.
     *
     * @param accountService сервис счетов
     */
    public AccountReadyLoad(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * Читает счёт после {@code ApplicationReadyEvent}: proxy уже на месте.
     *
     * @param event событие готовности контекста
     */
    @EventListener(ApplicationReadyEvent.class)
    public void loadOpenAccounts(ApplicationReadyEvent event) {
        AccountResponse account = accountService.findById(1);

        BeanSteps.commit(
                "accountReadyLoad",
                getClass(),
                "applicationReady",
                "accountId=" + account.id()
                        + " event=" + event.getClass().getSimpleName()
        );
    }
}
