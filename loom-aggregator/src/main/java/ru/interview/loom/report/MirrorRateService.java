package ru.interview.loom.report;

import java.util.Set;
import org.springframework.stereotype.Service;
import ru.interview.loom.client.CurrencyRateSource;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.model.CurrencyRate;

/**
 * Курс валюты от самого быстрого из нескольких зеркал.
 *
 * <p><b>Задание 3</b> (см. {@code TASKS.md}): опросить все зеркала из
 * {@code stub.currency-mirrors} параллельно и вернуть первый успешный ответ, отменив
 * остальные запросы. Подсказка: {@code Joiner.anySuccessfulOrThrow()}.</p>
 */
@Service
public class MirrorRateService {

    private final CurrencyRateSource currencyRateSource;
    private final StubProperties stubProperties;

    /**
     * Создаёт сервис.
     *
     * @param currencyRateSource источник курса (основной сервис и зеркала)
     * @param stubProperties     настройки заглушек (список зеркал)
     */
    public MirrorRateService(CurrencyRateSource currencyRateSource, StubProperties stubProperties) {
        this.currencyRateSource = currencyRateSource;
        this.stubProperties = stubProperties;
    }

    /**
     * Возвращает курс от первого успешно ответившего зеркала.
     *
     * @param currency       код валюты
     * @param failingMirrors зеркала, которые в этом запросе должны ответить ошибкой
     * @return курс; поле {@code source} — имя ответившего зеркала
     * @throws InterruptedException если прервали поток-обработчик
     */
    public CurrencyRate fastestRate(String currency, Set<String> failingMirrors) throws InterruptedException {
        // TODO Задание 3: StructuredTaskScope.open(Joiner.anySuccessfulOrThrow()) по всем зеркалам
        throw new UnsupportedOperationException("Задание 3: не реализовано");
    }
}
