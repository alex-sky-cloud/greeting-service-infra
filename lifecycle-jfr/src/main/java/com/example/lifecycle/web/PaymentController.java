package com.example.lifecycle.web;

import com.example.lifecycle.domain.dto.AccountPaymentsResponse;
import com.example.lifecycle.service.PaymentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-вход для платежей счёта.
 *
 * <ul>
 *     <li>{@code GET /accounts/{id}/payments} — платежи, прочитанные через Spring Data JPA;</li>
 *     <li>путь вложен в {@code /accounts}, потому что платёж принадлежит счёту.</li>
 * </ul>
 */
@RestController
@RequestMapping("/accounts")
public class PaymentController {

    private final PaymentService payments;

    /**
     * Сохраняет сервис платежей.
     *
     * @param payments сервис платежей
     */
    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    /**
     * Возвращает платежи счёта, новые сверху, и сумму проведённых платежей.
     *
     * @param id номер счёта из пути, например {@code 1}
     * @return платежи и сумма
     */
    @GetMapping("/{id}/payments")
    public AccountPaymentsResponse getPayments(@PathVariable long id) {
        return payments.findByAccount(id);
    }
}
