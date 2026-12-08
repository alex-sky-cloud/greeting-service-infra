package ru.interview.loom.client;

import org.springframework.web.client.RestClient;

/**
 * Обработчик HTTP-ошибок внешних сервисов для {@code RestClient.ResponseSpec.onStatus}.
 *
 * <p>Любой ответ с ошибкой превращается в {@link UpstreamException} с сообщением
 * {@code "<описание>: HTTP <код>"}.</p>
 */
public final class UpstreamErrors {

    private UpstreamErrors() {
    }

    /**
     * Строит обработчик, который бросает {@link UpstreamException}.
     *
     * @param service имя сервиса для ответа {@code 502}
     * @param label   начало сообщения, например {@code "биржа"}
     * @return обработчик для {@code onStatus(HttpStatusCode::isError, ...)}
     */
    public static RestClient.ResponseSpec.ErrorHandler failWith(String service, String label) {
        return (request, response) -> {
            throw new UpstreamException(service, label + ": HTTP " + response.getStatusCode().value());
        };
    }
}
