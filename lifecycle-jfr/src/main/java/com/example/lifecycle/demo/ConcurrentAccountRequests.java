package com.example.lifecycle.demo;

import com.example.lifecycle.jfr.PrintLifecycleRecording;
import jdk.jfr.Recording;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * После старта контекста несколько клиентов одновременно читают свой счёт и его платежи.
 *
 * <ul>
 *     <li>каждый клиент — виртуальный поток из {@code Executors.newThreadPerTaskExecutor};</li>
 *     <li>имена потоков {@code user-1}, {@code user-2}, {@code user-3} — их видно в JFR как {@code jdk.VirtualThreadStart};</li>
 *     <li>клиент вызывает {@code GET /accounts/{id}} (путь {@code JdbcTemplate}) и {@code GET /accounts/{id}/payments}
 *     (путь Spring Data JPA);</li>
 *     <li>после ответов запись JFR выгружается и печатается порядок шагов жизненного цикла.</li>
 * </ul>
 *
 * <p>{@code @Order(2)}: этот runner идёт после {@link BeanPostProcessorChain} ({@code @Order(1)}), чтобы вывод
 * {@code [bpp]} и {@code [proxy]} не перемешался с ответами клиентов.</p>
 */
@Component
@Order(2)
public class ConcurrentAccountRequests implements ApplicationRunner {

    private static final int MAX_ATTEMPTS = 10;

    private static final Duration RETRY_PAUSE = Duration.ofMillis(100);

    private final int serverPort;

    private final int users;

    private final Recording recording;

    /**
     * Принимает порт сервера, число клиентов и открытую запись JFR.
     *
     * @param serverPort порт Tomcat
     * @param users      сколько клиентов имитировать
     * @param recordingProvider запись из {@code main}; в тесте её может не быть
     */
    public ConcurrentAccountRequests(
            @Value("${server.port}") int serverPort,
            @Value("${lifecycle.demo.users}") int users,
            ObjectProvider<Recording> recordingProvider) {
        this.serverPort = serverPort;
        this.users = users;
        this.recording = recordingProvider.getIfAvailable();
    }

    /**
     * Запускает клиентов, ждёт ответы, печатает JFR.
     *
     * @param args аргументы командной строки, не используются
     * @throws Exception если запрос или выгрузка записи не удались
     */
    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (users > 0) {
            runClients();
        }

        if (recording == null) {
            return;
        }

        // Выгружаем буфер, не останавливая запись: приложение остаётся слушать порт.
        Path recordingFile = recording.getDestination();
        recording.dump(recordingFile);
        try {
            PrintLifecycleRecording.print(recordingFile);
        } catch (Exception failure) {
            System.out.println("Не удалось напечатать JFR: " + failure);
            failure.printStackTrace(System.out);
        }
    }

    /**
     * Запускает виртуальные потоки клиентов и печатает ответы.
     *
     * @throws Exception если запрос не удался
     */
    private void runClients() throws Exception {
        ThreadFactory namedVirtual = Thread.ofVirtual().name("user-", 1).factory();

        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(namedVirtual)) {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            List<Future<List<String>>> answers = new ArrayList<>();
            for (int number = 1; number <= users; number++) {
                long accountId = number;
                answers.add(executor.submit(() -> readAccountAndPayments(client, accountId)));
            }

            for (Future<List<String>> answer : answers) {
                for (String line : answer.get()) {
                    System.out.println("[demo] " + line);
                }
            }
        }
    }

    /**
     * Один клиент читает свой счёт, затем платежи этого счёта.
     *
     * @param client    HTTP-клиент
     * @param accountId номер счёта и одновременно номер клиента
     * @return две строки ответа
     * @throws Exception ошибка HTTP после нескольких попыток
     */
    private List<String> readAccountAndPayments(HttpClient client, long accountId) throws Exception {
        String account = getWithRetry(client, "/accounts/" + accountId);
        String payments = getWithRetry(client, "/accounts/" + accountId + "/payments");
        return List.of(account, payments);
    }

    /**
     * Повторяет запрос, пока Tomcat не примет соединение.
     *
     * @param client HTTP-клиент
     * @param path   путь, например {@code /accounts/1}
     * @return строка с потоком, путём, статусом и телом ответа
     * @throws Exception ошибка HTTP после нескольких попыток
     */
    private String getWithRetry(HttpClient client, String path) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return get(client, path);
            } catch (Exception failure) {
                last = failure;
                Thread.sleep(RETRY_PAUSE);
            }
        }
        throw last;
    }

    /**
     * Выполняет один GET-запрос.
     *
     * @param client HTTP-клиент
     * @param path   путь
     * @return строка с потоком, путём, статусом и телом ответа
     * @throws Exception ошибка HTTP
     */
    private String get(HttpClient client, String path) throws Exception {
        URI uri = URI.create("http://127.0.0.1:" + serverPort + path);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        return Thread.currentThread().getName()
                + "  GET " + path
                + "  " + response.statusCode()
                + "  " + response.body();
    }
}
