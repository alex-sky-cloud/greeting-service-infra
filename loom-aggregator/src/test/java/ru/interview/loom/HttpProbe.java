package ru.interview.loom;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Простой HTTP-клиент для интеграционных тестов: отправляет запрос и замеряет время.
 *
 * <p>Тесты работают «чёрным ящиком» через HTTP и JSON, поэтому компилируются даже тогда,
 * когда задания из {@code TASKS.md} ещё не сделаны (новых полей в record-типах нет).</p>
 */
final class HttpProbe {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /**
     * Ответ сервера.
     *
     * @param status    HTTP-статус
     * @param body      тело как JSON-дерево
     * @param elapsedMs время от отправки до получения ответа
     */
    record Reply(int status, JsonNode body, long elapsedMs) {
    }

    /**
     * Утилитный класс: экземпляры не нужны.
     */
    private HttpProbe() {
    }

    /**
     * Выполняет GET-запрос.
     *
     * @param port         порт приложения
     * @param pathAndQuery путь с параметрами, например {@code /api/report?fail=stock}
     * @return ответ
     */
    static Reply get(int port, String pathAndQuery) {
        return get(port, pathAndQuery, Map.of());
    }

    /**
     * Выполняет GET-запрос с заголовками.
     *
     * @param port         порт приложения
     * @param pathAndQuery путь с параметрами
     * @param headers      заголовки запроса
     * @return ответ
     */
    static Reply get(int port, String pathAndQuery, Map<String, String> headers) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + pathAndQuery));
        headers.forEach(request::header);
        long started = System.nanoTime();
        try {
            HttpResponse<String> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            long elapsedMs = (System.nanoTime() - started) / 1_000_000;
            JsonNode body = response.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(response.body());
            return new Reply(response.statusCode(), body, elapsedMs);
        } catch (IOException | InterruptedException failure) {
            throw new IllegalStateException("запрос " + pathAndQuery + " не выполнен", failure);
        }
    }
}
