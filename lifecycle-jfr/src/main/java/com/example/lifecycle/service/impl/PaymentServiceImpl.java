package com.example.lifecycle.service.impl;

import com.example.lifecycle.domain.dto.AccountPaymentsResponse;
import com.example.lifecycle.domain.dto.PaymentResponse;
import com.example.lifecycle.domain.entity.PaymentStatus;
import com.example.lifecycle.jfr.transaction.TransactionJfrSynchronization;
import com.example.lifecycle.jfr.transaction.TransactionSteps;
import com.example.lifecycle.repository.PaymentRepository;
import com.example.lifecycle.service.PaymentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;

/**
 * Сервис платежей на Spring Data JPA.
 *
 * <ul>
 *     <li>оба запроса к {@link PaymentRepository} идут в одной транзакции {@code PaymentServiceImpl.findByAccount()}:
 *     Spring Data присоединяет свои методы к уже открытой транзакции;</li>
 *     <li>сущности переводятся в DTO внутри транзакции, пока Hibernate ещё держит их в контексте персистентности.</li>
 * </ul>
 */
@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository payments;

    /**
     * Сохраняет репозиторий. Spring передаёт сюда proxy, который создал Spring Data.
     *
     * @param payments репозиторий платежей
     */
    public PaymentServiceImpl(PaymentRepository payments) {
        this.payments = payments;
    }

    /**
     * Читает платежи счёта и сумму проведённых платежей.
     *
     * <ul>
     *     <li>{@code TransactionSteps.commit()} показывает вход в метод:
     *     создаёт объект {@code TransactionStepEvent} и печатает сообщение
     *     {@code [tx] methodEnter  method=PaymentServiceImpl.findByAccount}.
     *     Java Flight Recorder потом читает этот объект;</li>
     *     <li>{@code TransactionSynchronizationManager.registerSynchronization()}
     *     вешает пользовательский класс {@code TransactionJfrSynchronization} на текущую transaction.
     *     Метод {@code findByAccount()} сам {@code commit} не делает:
     *     Spring делает его после {@code return};</li>
     *     <li>{@code TransactionJfrSynchronization} нужен, чтобы показать этот {@code commit} и закрытие.
     *     Spring вызывает {@code TransactionJfrSynchronization.beforeCommit()},
     *     {@code TransactionJfrSynchronization.afterCommit()}
     *     и {@code TransactionJfrSynchronization.afterCompletion()},
     *     а они снова вызывают {@code TransactionSteps.commit()}.</li>
     * </ul>
     *
     * @param accountId номер счёта
     * @return платежи и сумма
     */
    @Override
    @Transactional(readOnly = true)
    public AccountPaymentsResponse findByAccount(long accountId) {
        TransactionSteps.commit(
                "methodEnter",
                "PaymentServiceImpl.findByAccount",
                "accountId=" + accountId
        );
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionJfrSynchronization(
                        "PaymentServiceImpl.findByAccount"
                )
        );

        // Имя метода уже задаёт условие и сортировку.
        // Spring Data строит запрос сам, отдельный JPQL здесь не нужен.
        List<PaymentResponse> history =
                payments.findByAccountIdOrderByCreatedAtDesc(accountId)
                        .stream()
                        .map(payment -> new PaymentResponse(
                                        payment.getId(),
                                        payment.getAmount(),
                                        payment.getPurpose(),
                                        payment.getStatus(),
                                        payment.getCreatedAt()
                                )
                        )
                        .toList();

        // Сумма нужна только по платежам со статусом COMPLETED.
        // @Query задаёт этот отбор явно.
        BigDecimal completedTotal =
                payments.sumAmountByAccountIdAndStatus(accountId, PaymentStatus.COMPLETED);

        return new AccountPaymentsResponse(accountId, completedTotal, history);
    }
}
