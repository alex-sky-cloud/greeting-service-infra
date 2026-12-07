package ru.interview.loom.report;

import java.util.Set;
import org.springframework.stereotype.Service;
import ru.interview.loom.client.ExternalServicesClient;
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

    private final ExternalServicesClient client;
    private final StubProperties stubProperties;

    /**
     * Создаёт сервис.
     *
     * @param client         HTTP-клиент внешних сервисов
     * @param stubProperties настройки заглушек (список зеркал)
     */
    public MirrorRateService(ExternalServicesClient client, StubProperties stubProperties) {
        this.client = client;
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
