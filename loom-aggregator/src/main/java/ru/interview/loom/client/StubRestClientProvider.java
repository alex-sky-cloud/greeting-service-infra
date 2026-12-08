package ru.interview.loom.client;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import ru.interview.loom.config.StubProperties;

/**
 * Хранит {@link RestClient}, настроенный на адрес заглушек.
 *
 * <p>Отвечает только за то, куда ходить: адрес из {@code stub.base-url} или
 * {@code http://localhost:<фактический порт>}. Что и как запрашивать, решает
 * {@link ExternalServicesClient}.</p>
 */
@Component
public class StubRestClientProvider {

    private final RestClient.Builder restClientBuilder;
    private final StubProperties stubProperties;
    private final Environment environment;
    private volatile RestClient restClient;

    /**
     * Создаёт поставщика клиента.
     *
     * @param restClientBuilder билдер, автоматически настроенный Spring Boot
     * @param stubProperties    настройки заглушек
     * @param environment       окружение: из него берётся фактический порт сервера
     */
    public StubRestClientProvider(RestClient.Builder restClientBuilder,
                                  StubProperties stubProperties,
                                  Environment environment) {
        this.restClientBuilder = restClientBuilder;
        this.stubProperties = stubProperties;
        this.environment = environment;
    }

    /**
     * Лениво создаёт {@link RestClient} с адресом заглушек.
     *
     * <p>Лениво — потому что при {@code server.port=0} (тесты) фактический порт известен
     * только после старта сервера: Spring Boot кладёт его в свойство {@code local.server.port}.</p>
     *
     * @return готовый клиент
     */
    public RestClient client() {
        RestClient current = restClient;
        if (current == null) {
            String baseUrl = stubProperties.baseUrl();
            if (baseUrl == null || baseUrl.isBlank()) {
                baseUrl = "http://localhost:" + environment.getProperty("local.server.port",
                        environment.getProperty("server.port", "8080"));
            }
            current = restClientBuilder.baseUrl(baseUrl).build();
            restClient = current;
        }
        return current;
    }
}
