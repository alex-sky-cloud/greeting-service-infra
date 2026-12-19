package com.example.lifecycle.service;

import com.example.lifecycle.domain.dto.AccountPaymentsResponse;

/**
 * Операции с платежами, которые нужны веб-слою.
 *
 * <ul>
 *     <li>реализация — {@link com.example.lifecycle.service.impl.PaymentServiceImpl};</li>
 *     <li>данные читает Spring Data JPA, а не {@code JdbcTemplate}.</li>
 * </ul>
 */
public interface PaymentService {

    /**
     * Возвращает платежи счёта и сумму проведённых платежей.
     *
     * @param accountId номер счёта, например {@code 1}
     * @return платежи и сумма
     */
    AccountPaymentsResponse findByAccount(long accountId);
}
