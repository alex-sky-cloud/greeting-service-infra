package ru.interview.loom.stub;

import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ru.interview.loom.config.StubProperties;

/**
 * Предел нагрузки заглушки биржи: не больше {@code stub.stock-max-concurrent} одновременных
 * запросов, лишние получают {@code 429 Too Many Requests} (для задания 4).
 *
 * <p>Каждый успешный {@link #enter()} нужно закрыть вызовом {@link #leave()} в {@code finally}.</p>
 */
@Component
public class StockLoadLimiter {

    // Категория лога — StubController: строки в консоли те же, что до выделения класса
    private static final Logger log = LoggerFactory.getLogger(StubController.class);

    private final StubProperties stubProperties;
    private final AtomicInteger stockInFlight = new AtomicInteger();

    /**
     * Создаёт ограничитель.
     *
     * @param stubProperties настройки заглушек (предел одновременных запросов)
     */
    public StockLoadLimiter(StubProperties stubProperties) {
        this.stubProperties = stubProperties;
    }

    /**
     * Учитывает новый запрос к бирже.
     *
     * @throws ResponseStatusException {@code 429}, если запросов стало больше предела
     */
    public void enter() {
        int inFlight = stockInFlight.incrementAndGet();
        if (inFlight > stubProperties.stockMaxConcurrent()) {
            try {
                log.warn("stub stock: {} одновременных запросов при лимите {} -> 429",
                        inFlight, stubProperties.stockMaxConcurrent());
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "биржа перегружена");
            } finally {
                stockInFlight.decrementAndGet();
            }
        }
    }

    /**
     * Снимает учёт запроса после ответа.
     */
    public void leave() {
        stockInFlight.decrementAndGet();
    }
}
