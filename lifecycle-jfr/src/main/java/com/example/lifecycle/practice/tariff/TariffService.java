package com.example.lifecycle.practice.tariff;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Тарифы из конспекта шага 10.
 *
 * <ul>
 *     <li>прогрев кэша вызывает слушатель после {@code ApplicationReadyEvent}, через proxy.</li>
 * </ul>
 */
@Service
public class TariffService {

    /**
     * Вызов снаружи идёт через proxy, созданный на шаге 9.
     */
    @Transactional(readOnly = true)
    public void loadActiveTariffsToCache() {
        BeanSteps.commit("tariffService", getClass(), "loadActiveTariffsToCache", "");
    }
}
