package ru.interview.loom.report;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.interview.loom.client.ExternalServicesClient;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.config.StubProperties;
import ru.interview.loom.model.ClientReport;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ScenarioOptions;
import ru.interview.loom.support.ThreadLog;

/**
 * Та же сборка отчёта на «просто виртуальных потоках» и {@link Future} — для сравнения.
 *
 * <p>Потоки виртуальные, ждать дёшево, но группы задач нет: каждая {@code Future} живёт сама
 * по себе. Отсюда два варианта поведения при сбое одного сервиса:</p>
 * <ul>
 *   <li><b>{@code wait}</b> — executor в try-with-resources: {@code close()} ждёт <i>все</i>
 *   задачи, и ответ с ошибкой уходит только когда догрузятся ненужные новости;</li>
 *   <li><b>{@code leak}</b> — общий executor без закрытия: ошибка уходит сразу, но новости
 *   продолжают грузиться в фоне уже после ответа — утечка работы и потоков.</li>
 * </ul>
 * <p>Таймаута на весь ответ тоже нет: его пришлось бы считать вручную в каждом {@code get()}.</p>
 */
@Service
public class FutureReportService {

    private static final Logger log = LoggerFactory.getLogger(FutureReportService.class);

    private final ExternalServicesClient client;
    private final SubtaskTracker tracker;
    private final ReportAssembler assembler;
    private final StubProperties stubProperties;
    // Именованные виртуальные потоки future-N: в логах их легко отличить от report-N
    private static final ThreadFactory FUTURE_THREADS = Thread.ofVirtual().name("future-", 0).factory();

    // Общий executor для режима leak: задачи переживают запрос, который их запустил
    private final ExecutorService sharedExecutor = Executors.newThreadPerTaskExecutor(FUTURE_THREADS);

    /**
     * Создаёт сервис.
     *
     * @param client         HTTP-клиент внешних сервисов
     * @param tracker        лог и счётчики подзадач
     * @param assembler      сборщик отчёта
     * @param stubProperties настройки заглушек (список источников новостей)
     */
    public FutureReportService(ExternalServicesClient client, SubtaskTracker tracker, ReportAssembler assembler,
                               StubProperties stubProperties) {
        this.client = client;
        this.tracker = tracker;
        this.assembler = assembler;
        this.stubProperties = stubProperties;
    }

    /**
     * Собирает отчёт на {@code Future}.
     *
     * @param ticker   тикер
     * @param currency валюта клиента
     * @param scenario сценарий
     * @param leak     {@code true} — режим {@code leak}, {@code false} — режим {@code wait}
     * @return отчёт
     * @throws InterruptedException если прервали поток-обработчик
     * @throws UpstreamException    если упал внешний сервис
     */
    public ClientReport buildReport(String ticker, String currency, ScenarioOptions scenario, boolean leak)
            throws InterruptedException {
        // TODO Задание 7: параметр cancelOnFailure — при сбое вручную отменить остальные Future
        RequestClock clock = RequestClock.start();
        if (leak) {
            return collect(sharedExecutor, ticker, currency, scenario, clock, "futures-leak");
        }
        // close() у ExecutorService (Java 19+) ждёт завершения всех задач — даже ненужных
        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(FUTURE_THREADS)) {
            return collect(executor, ticker, currency, scenario, clock, "futures-wait");
        } finally {
            ThreadLog.info(log, clock, "executor: закрыт, все задачи завершены");
        }
    }

    /**
     * Запускает задачи и по очереди ждёт их результаты.
     *
     * @param executor executor с виртуальными потоками
     * @param ticker   тикер
     * @param currency валюта
     * @param scenario сценарий
     * @param clock    секундомер запроса
     * @param mode     имя режима для отчёта
     * @return отчёт
     * @throws InterruptedException если прервали поток-обработчик
     */
    private ClientReport collect(ExecutorService executor, String ticker, String currency, ScenarioOptions scenario,
                                 RequestClock clock, String mode) throws InterruptedException {
        Thread owner = Thread.currentThread();
        // submit() тоже запускает задачу в новом виртуальном потоке, но связи между задачами нет
        Future<CurrencyRate> rateFuture = executor.submit(
                () -> tracker.track("currency", clock, () -> client.currencyRate(currency, scenario)));
        Future<StockQuote> quoteFuture = executor.submit(
                () -> tracker.track("stock", clock, () -> client.stockQuote(ticker, scenario)));
        List<Future<NewsItem>> newsFutures = new ArrayList<>();
        for (StubProperties.Endpoint source : stubProperties.newsSources()) {
            newsFutures.add(executor.submit(() -> tracker.track("news:" + source.name(), clock,
                    () -> client.news(source.name(), source.delay(), ticker, scenario))));
        }
        ThreadLog.info(log, clock, mode + ": задачи запущены, жду get() по очереди");
        try {
            // get() по очереди: о сбое биржи узнаём, только когда дойдём до quoteFuture
            CurrencyRate rate = rateFuture.get();
            StockQuote quote = quoteFuture.get();
            List<NewsItem> news = new ArrayList<>();
            for (Future<NewsItem> newsFuture : newsFutures) {
                news.add(newsFuture.get());
            }
            return assembler.assemble(quote, rate, List.copyOf(news), mode, clock,
                    ThreadLog.describe(), owner.isVirtual());
        } catch (ExecutionException failure) {
            // Остальные Future никто не отменил: они продолжают работать
            ThreadLog.warn(log, clock, mode + ": сбой -> " + failure.getCause().getMessage()
                    + "; остальные задачи продолжают работать");
            throw failure.getCause() instanceof UpstreamException upstream
                    ? upstream
                    : new UpstreamException("unknown", String.valueOf(failure.getMessage()), failure);
        }
    }

    /**
     * Закрывает общий executor при остановке приложения.
     */
    @PreDestroy
    public void shutdown() {
        sharedExecutor.shutdownNow();
    }
}
