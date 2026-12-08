package ru.interview.loom.client;

import java.time.Duration;
import org.springframework.stereotype.Component;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.support.ScenarioOptions;

/**
 * Выбирает задержку, которую агрегатор передаст заглушке параметром {@code delayMs}.
 *
 * <p>Если сценарий просит сервис тормозить ({@code slow=...}), берётся {@code stub.slow-delay},
 * иначе — обычная задержка сервиса.</p>
 */
@Component
public class StubDelayPolicy {

    private final StubProperties stubProperties;

    /**
     * Создаёт политику задержек.
     *
     * @param stubProperties настройки заглушек
     */
    public StubDelayPolicy(StubProperties stubProperties) {
        this.stubProperties = stubProperties;
    }

    /**
     * Задержка ответа сервиса в этом сценарии.
     *
     * @param service     имя сервиса в сценарии, например {@code stock} или {@code reuters}
     * @param normalDelay обычная задержка сервиса
     * @param scenario    сценарий запроса
     * @return {@code stub.slow-delay}, если сервис должен тормозить, иначе {@code normalDelay}
     */
    public Duration delayFor(String service, Duration normalDelay, ScenarioOptions scenario) {
        return scenario.isSlow(service) ? stubProperties.slowDelay() : normalDelay;
    }
}
