package com.example.lifecycle.practice.proxy;

import org.springframework.stereotype.Repository;

/**
 * {@code @Repository} из конспекта шага 9.
 *
 * <ul>
 *     <li>{@code PersistenceExceptionTranslationPostProcessor} оборачивает этот bean
 *     через {@code PersistenceExceptionTranslationAdvisor}.</li>
 * </ul>
 */
@Repository
public class CustomerDao {

    /**
     * Учебный метод: ошибку перевода смотрят по proxy, не по реальной таблице.
     *
     * @return фиксированная метка
     */
    public String ping() {
        return "customer-dao";
    }
}
