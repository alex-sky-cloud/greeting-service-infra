package com.example.lifecycle.practice;

import org.springframework.stereotype.Repository;

/**
 * {@code @Repository} из конспекта шага 9.
 *
 * <p>{@code PersistenceExceptionTranslationPostProcessor} оборачивает этот bean
 * через {@code PersistenceExceptionTranslationAdvisor}.</p>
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
