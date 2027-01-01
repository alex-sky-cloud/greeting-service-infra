package com.example.lifecycle.demo;

import com.example.lifecycle.demo.impl.BeanPostProcessorChain;
import com.example.lifecycle.demo.properties.DemoProperties;
import com.example.lifecycle.demo.properties.StartupProperties;
import com.example.lifecycle.jfr.recording.PrintLifecycleRecording;
import com.example.lifecycle.practice.report.PracticeReport;
import jdk.jfr.Recording;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * После старта контекста несколько клиентов одновременно читают свой счёт и его платежи.
 *
 * <ul>
 *     <li>прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаги 1–11;</li>
 *     <li>затем выполните практическое задание в этом классе: запустите приложение и читайте консоль;</li>
 *     <li>этот класс печатает отчёты и JFR по всем шагам, затем запросы клиентов на шаге 10;</li>
 *     <li>каждый клиент — виртуальный поток из {@code java.util.concurrent.Executors.newThreadPerTaskExecutor()};</li>
 *     <li>имена потоков {@code user-1}, {@code user-2}, {@code user-3} — их видно в JFR как событие {@code jdk.VirtualThreadStart};</li>
 *     <li>клиент вызывает {@code GET /accounts/{id}} (путь {@code JdbcTemplate}) и {@code GET /accounts/{id}/payments}
 *     (путь Spring Data JPA);</li>
 *     <li>после ответов {@code jdk.jfr.Recording.dump()} выгружает запись,
 *     пользовательский класс {@link com.example.lifecycle.jfr.recording.PrintLifecycleRecording} печатает порядок шагов;</li>
 *     <li>это единственный {@code ApplicationRunner} после старта;</li>
 *     <li>отчёты класс не перечисляет сам: контейнер передаёт все {@link StartupReport}, порядок ключей приходит из {@link StartupProperties}, то есть из {@code application.yml};</li>
 *     <li>чтобы добавить новый тип отчёта, этот класс не меняйте: константа в {@link StartupReportKey}, строка в yaml и новый класс-{@link StartupReport}.</li>
 * </ul>
 */
@Component
public class ConcurrentAccountRequests implements ApplicationRunner {

    /**
     * Поставщик {@code WebServerApplicationContext}, не сам Tomcat:
     * <ul>
     *     <li>{@link ObjectProvider} — интерфейс Spring для отложенного получения bean.
     *     Он не содержит веб-сервер, а выдаёт контекст только по вызову {@code getIfAvailable()};</li>
     *     <li>при создании {@code ConcurrentAccountRequests} IoC-контейнер передаёт в конструктор
     *     объект-поставщик {@code DefaultListableBeanFactory$DependencyObjectProvider}.
     *     Этот объект не является bean;</li>
     *     <li>когда {@code ConcurrentAccountRequests} уже создан, {@code WebServerApplicationContext} уже лежит
     *     в IoC-контейнере: это тот же контекст, который сейчас поднимается.
     *     {@link ObjectProvider} копию этого объекта в поле не кладёт.
     *     Метод {@code getIfAvailable()} позже берёт ссылку на этот контекст из IoC-контейнера;</li>
     *     <li>конструктору не нужен запущенный Tomcat, поэтому Spring не требует веб-сервер в момент создания этого класса;</li>
     *     <li>порт нужен позже, в {@link #run(ApplicationArguments)}, когда клиенты уже вызывают HTTP.
     *     Тогда метод {@code getIfAvailable()} отдаёт контекст, и {@link #serverPort()} читает живой порт;</li>
     *     <li>в тесте без веб-сервера bean нет: {@code getIfAvailable()} вернёт {@code null},
     *     создание {@code ConcurrentAccountRequests} не упадёт.</li>
     * </ul>
     */
    private final ObjectProvider<WebServerApplicationContext> webServerContext;

    private final DemoProperties demoProperties;

    private final Recording recording;

    private final StartupProperties startupProperties;

    private final Map<StartupReportKey, StartupReport> reportsByKey;

    /**
     * Принимает веб-контекст, настройки демонстрации, запись JFR, список отчётов и порядок ключей.
     *
     * <ul>
     *     <li>{@code startupReports} — параметр конструктора, который является списком {@link StartupReport};</li>
     *     <li>класс {@code ConcurrentAccountRequests} список {@code startupReports} не заполняет.
     *     Этот список заполняет IoC-контейнер: он ищет все bean типа {@link StartupReport} и передаёт их в конструктор;</li>
     *     <li>порядок печати задают ключи {@link StartupReportKey}, которые использует метод {@link #printStartupReports()}.
     *     Сами ключи приходят из метода {@link StartupProperties#getReports()}.</li>
     * </ul>
     *
     * @param webServerContext  контекст с Tomcat, если веб-сервер запущен
     * @param demoProperties    число клиентов и повтор HTTP из yaml
     * @param recordingProvider запись из {@code main}; в тесте её может не быть
     * @param startupReports    параметр конструктора, список {@link StartupReport}
     * @param startupProperties ключи {@link StartupReportKey} для метода {@link #printStartupReports()}
     */
    public ConcurrentAccountRequests(
            ObjectProvider<WebServerApplicationContext> webServerContext,
            DemoProperties demoProperties,
            ObjectProvider<Recording> recordingProvider,
            List<StartupReport> startupReports,
            StartupProperties startupProperties) {

        this.webServerContext = webServerContext;
        this.demoProperties = demoProperties;
        this.recording = recordingProvider.getIfAvailable();
        this.startupProperties = startupProperties;

        // Параметр startupReports — список реализаций интерфейса StartupReport.
        // Реализация StartupReport — объект одного отчёта, который печатают после старта.
        // Метод getKey() у этой реализации возвращает ключ типа StartupReportKey.
        // Метод mapByKey() кладёт реализацию в Map<StartupReportKey, StartupReport> под этим ключом.
        this.reportsByKey = mapByKey(startupReports);

        printCollectedReports(
                "конструктор ConcurrentAccountRequests получил List<StartupReport> от контейнера"
        );
    }

    /**
     * Реализация метода {@link ApplicationRunner#run(ApplicationArguments)}.
     * <p>
     * {@code ApplicationRunner} — интерфейс Spring Boot. Spring вызывает метод {@code run()}
     * после старта {@code ApplicationContext}, когда bean уже созданы.
     * Этот интерфейс нужен, чтобы выполнить код один раз сразу после старта приложения.
     * <p>
     * В этом методе выполняются такие шаги:
     * <ul>
     *     <li>метод {@link #printStartupReports()} вызывает метод {@code print()} у каждой реализации
     *     интерфейса {@link StartupReport}. Порядок вызова задают ключи {@link StartupReportKey}
     *     из метода {@link StartupProperties#getReports()}.
     *     <ul>
     *         <li>{@link BeanPostProcessorChain} печатает порядок {@code BeanPostProcessor} и advisors у proxy;</li>
     *         <li>{@link PracticeReport} печатает класс в {@code BeanDefinition}
     *         и объект, который лежит в контейнере.</li>
     *     </ul>
     *     </li>
     *     <li>метод {@link #runClients()} создаёт виртуальные потоки {@code user-N}
     *     и каждый поток вызывает {@code GET /accounts/{id}} и {@code GET /accounts/{id}/payments}
     *     у этого же приложения;</li>
     *     <li>метод {@code Recording.dump()} копирует накопленные события JFR в файл {@code .jfr};</li>
     *     <li>метод {@link PrintLifecycleRecording#print(java.nio.file.Path)} печатает шаги из этого файла в консоль.</li>
     * </ul>
     *
     * @param args аргументы командной строки, не используются
     * @throws Exception если запрос или выгрузка записи не удались
     */
    @Override
    public void run(ApplicationArguments args) throws Exception {

        printStartupReports();

        if (demoProperties.getUsers() > 0) {
            runClients();
        }

        if (recording == null) {
            return;
        }

        Path recordingFile = recording.getDestination();

        // Метод Recording.dump() копирует накопленные события в файл.
        recording.dump(recordingFile);

        try {
            PrintLifecycleRecording.print(recordingFile);
        } catch (Exception failure) {
            System.out.println("Не удалось напечатать JFR: " + failure);
            failure.printStackTrace(System.out);
        }
    }

    /**
     * Строит карту, чтобы вызвать реализации {@link StartupReport} в заданном порядке:
     * <ul>
     *     <li>каждая реализация делает свою работу в методе {@link StartupReport#print()};</li>
     *     <li>IoC-контейнер отдаёт реализации списком без этого порядка;</li>
     *     <li>метод {@link #printStartupReports()} должен вызвать их в порядке ключей {@link StartupReportKey}
     *     из метода {@link StartupProperties#getReports()};</li>
     *     <li>для этого нужна карта {@code Map<StartupReportKey, StartupReport>};</li>
     *     <li>параметр {@code startupReports} — тот же список, который IoC-контейнер передал в конструктор
     *     {@code ConcurrentAccountRequests};</li>
     *     <li>IoC-контейнер ищет все bean типа {@link StartupReport} и передаёт их списком.
     *     Метод {@code mapByKey()} список не заполняет;</li>
     *     <li>у каждой реализации метод {@link StartupReport#getKey()} возвращает ключ {@link StartupReportKey};</li>
     *     <li>метод {@code mapByKey()} кладёт реализацию в карту под этим ключом;</li>
     *     <li>метод {@link #printStartupReports()} идёт по ключам из {@link StartupProperties#getReports()}
     *     и для каждого ключа вызывает {@link StartupReport#print()} у реализации из карты.</li>
     * </ul>
     *
     * @param startupReports список реализаций {@link StartupReport} из конструктора
     * @return карта: ключ {@link StartupReportKey} → реализация {@link StartupReport}
     */
    private Map<StartupReportKey, StartupReport> mapByKey(List<StartupReport> startupReports) {

        Map<StartupReportKey, StartupReport> byKey = new EnumMap<>(StartupReportKey.class);

        for (StartupReport report : startupReports) {

            StartupReportKey key = report.getKey();
            StartupReport previous = byKey.put(key, report);

            if (previous != null) {
                throw new IllegalStateException("Два обработчика для ключа " + key);
            }
        }

        return byKey;
    }

    /**
     * Печатает в консоль, какие реализации {@link StartupReport} собрал IoC-контейнер
     * и в каком порядке их вызовет метод {@link #printStartupReports()}:
     * <ul>
     *     <li>метод {@code printCollectedReports()} сам реализации не вызывает;</li>
     *     <li>сначала печатает ключ и класс каждой реализации из карты {@code reportsByKey};</li>
     *     <li>карту собрал метод {@link #mapByKey(java.util.List)};</li>
     *     <li>затем печатает ключи {@link StartupReportKey} из метода {@link StartupProperties#getReports()};</li>
     *     <li>параметр {@code when} — строка, в какой момент вызвали метод {@code printCollectedReports()}:
     *     конструктор {@code ConcurrentAccountRequests} или метод {@link #printStartupReports()}.</li>
     * </ul>
     *
     * @param when момент вызова: конструктор или метод {@link #printStartupReports()}
     */
    private void printCollectedReports(String when) {

        System.out.println();
        System.out.println("[startup] " + when);
        System.out.println("[startup] ключ — StartupReportKey из getKey(), не имя bean.");

        for (Map.Entry<StartupReportKey, StartupReport> entry : reportsByKey.entrySet()) {

            System.out.println("[startup] собран  key=" + entry.getKey()
                    + "  class=" + entry.getValue().getClass().getName());
        }

        for (StartupReportKey key : startupProperties.getReports()) {

            System.out.println("[startup] yaml  key=" + key);
        }
    }

    /**
     * Вызывает реализации {@link StartupReport} в заданном порядке:
     * <ul>
     *     <li>сначала метод {@link #printCollectedReports(String)} печатает, какие реализации собрал IoC-контейнер
     *     и какие ключи задал метод {@link StartupProperties#getReports()};</li>
     *     <li>затем метод {@code printStartupReports()} идёт по ключам {@link StartupReportKey}
     *     из метода {@link StartupProperties#getReports()};</li>
     *     <li>для каждого ключа достаёт реализацию из карты {@code reportsByKey}
     *     и вызывает метод {@link StartupReport#print()};</li>
     *     <li>карту собрал метод {@link #mapByKey(java.util.List)};</li>
     *     <li>чтобы добавить новый тип, метод {@code printStartupReports()} не меняют:
     *     константа в {@link StartupReportKey}, строка в {@code application.yml} и новый класс-реализация от {@link StartupReport}.</li>
     * </ul>
     */
    private void printStartupReports() {

        printCollectedReports("после старта контейнера печатаем отчёты по ключам из application.yml");

        for (StartupReportKey key : startupProperties.getReports()) {

            StartupReport report = reportsByKey.get(key);

            if (report == null) {
                throw new IllegalStateException(
                        "Нет обработчика для ключа " + key
                                + ". Контейнер собрал " + reportsByKey.keySet());
            }

            System.out.println("[startup] печатаем key=" + key);
            report.print();
        }
    }

    /**
     * Отправляет виртуальные потоки клиентов к {@code GET /accounts/{id}} и {@code GET /accounts/{id}/payments}:
     * <ul>
     *     <li>метод {@code runClients()} не запускает клиентов по одному, каждый после предыдущего;</li>
     *     <li>цикл вызывает {@code ExecutorService.submit()} сначала для {@code user-1}, потом для {@code user-2},
     *     потом для {@code user-3}. Метод {@code submit()} не ждёт окончания предыдущего клиента;</li>
     *     <li>три виртуальных потока работают одновременно;</li>
     *     <li>имена {@code user-1} … {@code user-N} выдаёт фабрика {@code Thread.ofVirtual().name("user-", 1)}
     *     в порядке создания потока. Это порядок имён, не порядок окончания запросов;</li>
     *     <li>печать в консоль идёт по порядку списка: цикл {@code Future.get()} сначала ждёт первого клиента,
     *     потом второго;</li>
     *     <li>чтобы следующий виртуальный поток начинал работу только после предыдущего,
     *     метод {@code Future.get()} нужно вызвать в том же цикле сразу после {@code submit()},
     *     до отправки следующей задачи. В этом методе так не делают;</li>
     *     <li>{@code HttpClient} и {@code ExecutorService} закрывает try-with-resources.</li>
     * </ul>
     *
     * @throws Exception если запрос не удался
     */
    private void runClients() throws Exception {

        // Фабрика создаёт виртуальные потоки с именами user-1, user-2, user-3.
        ThreadFactory namedVirtual = Thread.ofVirtual().name("user-", 1).factory();

        // По выходе из блока закроются ExecutorService и HttpClient.
        try (
                ExecutorService executor = Executors.newThreadPerTaskExecutor(namedVirtual);
                HttpClient client = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(5))
                        .build()
        ) {

            // Список Future: по одному результату на каждого клиента.
            List<Future<List<String>>> answers = new ArrayList<>();
            int users = demoProperties.getUsers();

            // Цикл только отправляет задачи. submit() не ждёт окончания предыдущего клиента.
            for (int number = 1; number <= users; number++) {

                long accountId = number;
                answers.add(executor.submit(() -> readAccountAndPayments(client, accountId)));
            }

            // get() ждёт ответ этого клиента и печатает строки. Цикл идёт по порядку списка.
            for (Future<List<String>> answer : answers) {

                for (String line : answer.get()) {

                    System.out.println("[demo] " + line);
                }
            }
        }
    }

    /**
     * Один виртуальный поток читает счёт, затем платежи этого счёта:
     * <ul>
     *     <li>метод {@code readAccountAndPayments()} вызывает {@link #getWithRetry(HttpClient, String)}
     *     сначала для {@code GET /accounts/{id}};</li>
     *     <li>затем вызывает {@link #getWithRetry(HttpClient, String)}
     *     для {@code GET /accounts/{id}/payments};</li>
     *     <li>внутри одного клиента эти два запроса идут по очереди, не одновременно;</li>
     *     <li>метод возвращает две строки для печати в {@link #runClients()}.</li>
     * </ul>
     *
     * @param client    {@code HttpClient} из {@link #runClients()}
     * @param accountId номер счёта и номер клиента {@code user-N}
     * @return две строки ответа
     * @throws Exception если запрос не удался после повторов
     */
    private List<String> readAccountAndPayments(HttpClient client, long accountId) throws Exception {

        String account = getWithRetry(client, "/accounts/" + accountId);
        String payments = getWithRetry(client, "/accounts/" + accountId + "/payments");

        return List.of(account, payments);
    }

    /**
     * Повторяет один GET, если метод {@link #get(HttpClient, String)} бросил исключение:
     * <ul>
     *     <li>метод {@code getWithRetry()} сам HTTP не собирает, запрос делает метод {@link #get(HttpClient, String)};</li>
     *     <li>число попыток берёт метод {@link DemoProperties#getHttpMaxAttempts()};</li>
     *     <li>исключение сразу не бросают: его кладут в {@code last}, чтобы повторить запрос;</li>
     *     <li>{@code Thread.sleep(retryPause)} делает паузу между попытками, чтобы Tomcat успел принять соединение;</li>
     *     <li>длительность паузы берёт метод {@link DemoProperties#getHttpRetryPause()};</li>
     *     <li>если все попытки не удались, метод {@code getWithRetry()} бросает {@code last};</li>
     *     <li>Spring MVC повторы исходящего HTTP не делает: он принимает входящий запрос в контроллере;</li>
     *     <li>для исходящего вызова в экосистеме Spring берут библиотеку Spring Retry с {@code @Retryable}
     *     или библиотеку Resilience4j;</li>
     *     <li>Spring Retry повторяет вызов метода. Resilience4j даёт повтор, circuit breaker и ограничение частоты;</li>
     *     <li>у {@code RestClient} и {@code WebClient} повтор можно повесить на сам клиент;</li>
     *     <li>здесь цикл, потому что это учебное ожидание Tomcat на том же приложении, без новой зависимости
     *     и без ещё одного proxy в записи JFR.</li>
     * </ul>
     *
     * @param client {@code HttpClient} из {@link #runClients()}
     * @param path   путь, например {@code /accounts/1}
     * @return строка с потоком, путём, статусом и телом ответа
     * @throws Exception если все попытки не удались
     */
    private String getWithRetry(HttpClient client, String path) throws Exception {

        Exception last = null;
        int maxAttempts = demoProperties.getHttpMaxAttempts();
        Duration retryPause = demoProperties.getHttpRetryPause();

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {

            try {
                return get(client, path);
            } catch (Exception failure) {
                // Сохраняем ошибку: сразу бросать нельзя, запрос ещё повторят.
                last = failure;
                // Пауза, чтобы Tomcat успел принять соединение до следующей попытки.
                Thread.sleep(retryPause);
            }
        }

        // Попытки кончились. Бросаем ошибку последнего get().
        assert last != null;
        throw last;
    }

    /**
     * Отправляет один GET на это же приложение:
     * <ul>
     *     <li>метод {@code get()} сам повторы не делает, повторы делает {@link #getWithRetry(HttpClient, String)};</li>
     *     <li>порт берёт метод {@link #serverPort()} у уже запущенного Tomcat;</li>
     *     <li>метод {@code HttpClient.send()} отправляет запрос на {@code http://127.0.0.1} и этот порт;</li>
     *     <li>метод возвращает имя виртуального потока, путь, статус и тело ответа.</li>
     * </ul>
     *
     * @param client {@code HttpClient} из {@link #runClients()}
     * @param path   путь, например {@code /accounts/1}
     * @return строка с потоком, путём, статусом и телом ответа
     * @throws Exception если запрос не удался
     */
    private String get(HttpClient client, String path) throws Exception {

        int serverPort = serverPort();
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

    /**
     * Берёт порт, на котором Tomcat слушает сейчас:
     * <ul>
     *     <li>метод {@link #get(HttpClient, String)} собирает URL {@code http://127.0.0.1:порт/accounts/1};</li>
     *     <li>порт не читают из {@code @Value("${server.port}")}: в yaml может быть {@code 8086},
     *     а приложение поднимут на {@code 8087}, если {@code 8086} занят;</li>
     *     <li>в тесте порт часто случайный, цифра из yaml тогда врёт;</li>
     *     <li>метод {@code serverPort()} спрашивает уже запущенный Tomcat через
     *     {@code WebServerApplicationContext.getWebServer().getPort()};</li>
     *     <li>поле {@code webServerContext} имеет тип {@code ObjectProvider<WebServerApplicationContext>}.
     *     Метод {@code ObjectProvider.getIfAvailable()} отдаёт контекст, если bean есть, и {@code null}, если веб-сервера нет.
     *     Так в тесте без Tomcat конструктор не падает.</li>
     * </ul>
     *
     * @return порт, который слушает веб-сервер
     */
    private int serverPort() {

        // getIfAvailable() отдаёт bean, если IoC-контейнер его создал. Если bean нет, вернёт null и не бросит исключение.
        WebServerApplicationContext context = webServerContext.getIfAvailable();

        if (context == null || context.getWebServer() == null) {
            throw new IllegalStateException("Веб-сервер не запущен, порт взять негде");
        }

        return context.getWebServer().getPort();
    }
}
