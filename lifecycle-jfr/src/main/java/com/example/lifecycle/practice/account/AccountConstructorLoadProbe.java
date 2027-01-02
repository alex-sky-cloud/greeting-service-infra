package com.example.lifecycle.practice.account;

import com.example.lifecycle.domain.dto.AccountResponse;
import com.example.lifecycle.jfr.bean.BeanSteps;
import com.example.lifecycle.jfr.transaction.TransactionSteps;
import com.example.lifecycle.repository.AccountRepository;
import com.example.lifecycle.service.impl.AccountServiceImpl;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Этот класс предназначен для того, чтобы показать ошибочный путь шага 4.
 * Его нет в обычном запуске.
 *
 * <ul>
 *     <li>конструктор рабочего сервиса {@link AccountServiceImpl} только сохраняет зависимости;</li>
 *     <li>этот probe включают свойством {@code lifecycle.practice.constructor-load=constructor};</li>
 *     <li>из конструктора вызывают {@code AccountConstructorLoadProbe.findById()} через {@code this}.
 *     Proxy ещё нет, поэтому {@code @Transactional} не открывает транзакцию;</li>
 *     <li>правильный путь — {@link AccountReadyLoad}: вызов после {@code ApplicationReadyEvent} идёт в proxy.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(
        name = "lifecycle.practice.constructor-load",
        havingValue = "constructor"
)
public class AccountConstructorLoadProbe {

    private final AccountRepository accounts;

    /**
     * Сохраняет репозиторий и сразу вызывает бизнес-метод. Так в рабочем сервисе не делают.
     *
     * @param accounts репозиторий счетов
     */
    public AccountConstructorLoadProbe(AccountRepository accounts) {
        this.accounts = accounts;

        BeanSteps.commit(
                "accountConstructorLoadProbe",
                getClass(),
                "constructor",
                "AccountRepository type=" + accounts.getClass().getSimpleName()
        );

        AccountResponse account = this.findById(1);
        BeanSteps.commit(
                "accountConstructorLoadProbe",
                getClass(),
                "constructor-load",
                "accountId=" + account.id()
        );
    }

    /**
     * Читает счёт. Из конструктора вызов идёт мимо proxy, транзакции нет.
     *
     * <ul>
     *     <li>{@code TransactionSteps.commit()} показывает вход в метод:
     *     создаёт объект {@code TransactionStepEvent} и печатает сообщение
     *     {@code [tx] methodEnter  method=AccountConstructorLoadProbe.findById  txActive=false}.
     *     Java Flight Recorder потом читает этот объект;</li>
     *     <li>{@code TransactionSynchronizationManager.registerSynchronization()} здесь не вызывают:
     *     транзакции нет, вешать {@code TransactionJfrSynchronization} некуда.
     *     Поэтому сообщений {@code beforeCommit} и {@code afterCommit} у этого вызова не будет.</li>
     * </ul>
     *
     * @param id номер счёта
     * @return счёт в формате ответа
     */
    @Transactional(readOnly = true)
    public AccountResponse findById(long id) {
        boolean txActive = TransactionSynchronizationManager.isActualTransactionActive();

        TransactionSteps.commit(
                "methodEnter",
                "AccountConstructorLoadProbe.findById",
                "id=" + id + " txActive=" + txActive);

        return accounts.findById(id)
                .map(account -> new AccountResponse(
                                account.id(),
                                account.ownerName(),
                                account.balance()
                        )
                )
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "account " + id + " not found"));
    }
}
