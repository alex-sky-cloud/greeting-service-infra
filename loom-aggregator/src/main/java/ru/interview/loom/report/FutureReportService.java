package ru.interview.loom.report;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.interview.loom.client.UpstreamException;
import ru.interview.loom.model.ClientReport;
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
 *
 * <p>Здесь выбор executor и его жизненный цикл; сами {@code submit()} и {@code get()} —
 * в {@link FutureReportCollector}.</p>
 */
@Service
public class FutureReportService {

    private static final Logger log = LoggerFactory.getLogger(FutureReportService.class);

    private final FutureReportCollector collector;
    // Именованные виртуальные потоки future-N: в логах их легко отличить от report-N
    private static final ThreadFactory FUTURE_THREADS = Thread.ofVirtual().name("future-", 0).factory();

    // Общий executor для режима leak: задачи переживают запрос, который их запустил
    private final ExecutorService sharedExecutor = Executors.newThreadPerTaskExecutor(FUTURE_THREADS);

    /**
     * Создаёт сервис.
     *
     * @param collector сбор отчёта на {@code Future} в переданном executor
     */
    public FutureReportService(FutureReportCollector collector) {
        this.collector = collector;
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
            return collector.collect(sharedExecutor, ticker, currency, scenario, clock, "futures-leak");
        }
        // close() у ExecutorService (Java 19+) ждёт завершения всех задач — даже ненужных
        try (ExecutorService executor = Executors.newThreadPerTaskExecutor(FUTURE_THREADS)) {
            return collector.collect(executor, ticker, currency, scenario, clock, "futures-wait");
        } finally {
            ThreadLog.info(log, clock, "executor: закрыт, все задачи завершены");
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
