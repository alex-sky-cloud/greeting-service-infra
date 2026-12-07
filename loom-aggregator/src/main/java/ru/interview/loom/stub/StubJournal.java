package ru.interview.loom.stub;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.springframework.stereotype.Component;

/**
 * Журнал входящих запросов к заглушкам: какой сервис вызвали и с каким {@code X-Request-Id}.
 *
 * <p>Нужен для проверки задания 5: по журналу видно, дошёл ли идентификатор запроса
 * до каждого внешнего вызова.</p>
 */
@Component
public class StubJournal {

    /**
     * Запись журнала.
     *
     * @param service   имя сервиса, например {@code news:reuters}
     * @param requestId значение заголовка {@code X-Request-Id} или {@code null}
     */
    public record Entry(String service, String requestId) {
    }

    private final ConcurrentLinkedQueue<Entry> entries = new ConcurrentLinkedQueue<>();

    /**
     * Создаёт пустой журнал; Spring вызывает конструктор сам.
     */
    public StubJournal() {
    }

    /**
     * Добавляет запись.
     *
     * @param service   имя сервиса
     * @param requestId идентификатор запроса из заголовка, может быть {@code null}
     */
    public void record(String service, String requestId) {
        entries.add(new Entry(service, requestId));
    }

    /**
     * Возвращает записи с заданным идентификатором запроса.
     *
     * @param requestId идентификатор
     * @return записи в порядке поступления
     */
    public List<Entry> findByRequestId(String requestId) {
        return entries.stream()
                .filter(entry -> Objects.equals(entry.requestId(), requestId))
                .toList();
    }
}
