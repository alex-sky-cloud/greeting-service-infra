package ru.interview.loom.stub;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ThreadLog;

/**
 * Поведение заглушки внешнего сервиса: запись в журнал, задержка ответа и ответ {@code 503}
 * по запросу.
 */
@Component
public class StubLatencyEmulator {

    // Категория лога — StubController: строки в консоли те же, что до выделения класса
    private static final Logger log = LoggerFactory.getLogger(StubController.class);

    private final StubJournal journal;

    /**
     * Создаёт эмулятор.
     *
     * @param journal журнал входящих запросов
     */
    public StubLatencyEmulator(StubJournal journal) {
        this.journal = journal;
    }

    /**
     * Общая логика заглушки: записать в журнал, подождать, при необходимости упасть.
     *
     * @param service   имя сервиса для журнала и лога
     * @param delayMs   задержка
     * @param fail      ответить ли {@code 503}
     * @param requestId идентификатор запроса из заголовка
     * @throws InterruptedException если поток прервали во время задержки
     */
    public void emulate(String service, long delayMs, boolean fail, String requestId) throws InterruptedException {
        RequestClock clock = RequestClock.start();
        journal.record(service, requestId);
        // Thread.sleep на виртуальном потоке не держит поток ОС: носитель свободен
        Thread.sleep(delayMs);
        if (fail) {
            ThreadLog.warn(log, clock, "stub " + service + ": отвечаю 503");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, service + " недоступен");
        }
        ThreadLog.info(log, clock, "stub " + service + ": отвечаю 200");
    }
}
