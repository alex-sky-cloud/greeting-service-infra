package com.example.lifecycle.service;

import com.example.lifecycle.domain.dto.AccountResponse;

/**
 * Операции со счётом, которые нужны веб-слою.
 *
 * <ul>
 *     <li>контроллер зависит от интерфейса и не знает, как устроена реализация и какой у неё proxy;</li>
 *     <li>реализация — {@link com.example.lifecycle.service.impl.AccountServiceImpl}.</li>
 * </ul>
 */
public interface AccountService {

    /**
     * Возвращает счёт по номеру.
     *
     * @param id номер счёта, например {@code 1}
     * @return счёт в формате ответа
     * @throws org.springframework.web.server.ResponseStatusException HTTP 404, если счёта нет
     */
    AccountResponse findById(long id);
}
