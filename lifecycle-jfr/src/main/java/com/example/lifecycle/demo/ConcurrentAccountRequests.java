package com.example.lifecycle.demo;

import com.example.lifecycle.jfr.PrintLifecycleRecording;
import jdk.jfr.Recording;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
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
 * После старта контекста три клиента одновременно читают счета.
 *
 * <ul>
 *     <li>каждый клиент — виртуальный поток из {@code Executors.newThreadPerTaskExecutor};</li>
 *     <li>имена потоков {@code user-1}, {@code user-2}, {@code user-3} — их видно в JFR как {@code jdk.VirtualThreadStart};</li>
 *     <li>запрос идёт через HTTP на единственный endpoint {@code GET /accounts/{id}}, как обычный пользователь;</li>
 *     <li>после ответов запись JFR выгружается и печатается порядок шагов жизненного цикла.</li>
 * </ul>
 */
@Component
public class ConcurrentAccountRequests implements ApplicationRunner {

    private final int serverPort;

    private final int users;

    private final Recording recording;

    /**
     * Принимает порт сервера, число клиентов и открытую запись JFR.
     *
     * @param serverPort порт Tomcat
     * @param users      сколько клиентов имитировать
     * @param recording  запись, запущенная в {@code main}; путь к файлу берётся из неё
     */
    public ConcurrentAccountRequests(
            @Value("${server.port}") int serverPort,
            @Value("${lifecycle.demo.users}") int users,
            Recording recording) {
        this.serverPort = serverPort;
        this.users = users;
        this.recording = recording;
    }

    /**
     * Запускает клиентов, ждёт ответы, печатает JFR.
     *
     * @param args аргументы командной строки, не используются
     * @throws Exception если запрос или выгрузка записи не удались
     */
    @Override
    public void run(ApplicationArguments args) throws Exception {
        ThreadFactory namedVirtual = Thread.ofVirtual().name("user-", 1).factory();

        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(namedVirtual)) {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            List<Future<String>> answers = new ArrayList<>();
            for (int number = 1; number <= users; number++) {
                long accountId = number;
                answers.add(executor.submit(() -> getAccountWithRetry(client, accountId)));
            }

            for (Future<String> answer : answers) {
                System.out.println("[demo] " + answer.get());
            }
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
     * Повторяет запрос, пока Tomcat не примет соединение.
     *
     * @param client    HTTP-клиент
     * @param accountId номер счёта
     * @return тело ответа
     * @throws Exception ошибка HTTP после нескольких попыток
     */
    private String getAccountWithRetry(HttpClient client, long accountId) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= 10; attempt++) {
            try {
                return getAccount(client, accountId);
            } catch (Exception failure) {
                last = failure;
                Thread.sleep(100);
            }
        }
        throw last;
    }

    /**
     * Один клиент читает свой счёт через REST.
     *
     * @param client    HTTP-клиент
     * @param accountId номер счёта и одновременно номер клиента
     * @return тело ответа
     * @throws Exception ошибка HTTP
     */
    private String getAccount(HttpClient client, long accountId) throws Exception {
        URI uri = URI.create("http://127.0.0.1:" + serverPort + "/accounts/" + accountId);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        return Thread.currentThread().getName()
                + "  GET /accounts/" + accountId
                + "  " + response.statusCode()
                + "  " + response.body();
    }
}
