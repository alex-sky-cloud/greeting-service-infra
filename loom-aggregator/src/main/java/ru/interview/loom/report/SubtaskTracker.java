package ru.interview.loom.report;

import java.io.InterruptedIOException;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.SubtaskStats;
import ru.interview.loom.support.SubtaskStats.Outcome;
import ru.interview.loom.support.ThreadLog;

/**
 * Обёртка над вызовом внешнего сервиса внутри подзадачи: лог старта и исхода, счётчики.
 *
 * <p>Используется и в варианте со {@code StructuredTaskScope}, и в варианте на
 * {@code Future}, чтобы логи и счётчики двух вариантов можно было сравнить.</p>
 */
@Component
public class SubtaskTracker {

    private static final Logger log = LoggerFactory.getLogger(SubtaskTracker.class);

    private final SubtaskStats stats;

    /**
     * Создаёт трекер.
     *
     * @param stats счётчики исходов
     */
    public SubtaskTracker(SubtaskStats stats) {
        this.stats = stats;
    }

    /**
     * Выполняет действие и фиксирует исход: успех, сбой или отмена.
     *
     * <p>Отмена распознаётся по прерыванию: scope при отмене вызывает
     * {@code Thread.interrupt()} у потоков незавершённых подзадач. Блокирующий
     * HTTP-вызов на прерывание бросает исключение, и подзадача быстро завершается.</p>
     *
     * @param service имя сервиса для лога и счётчиков
     * @param clock   секундомер запроса
     * @param action  вызов внешнего сервиса
     * @param <V>     тип результата
     * @return результат действия
     * @throws Exception исключение действия без изменений
     */
    public <V> V track(String service, RequestClock clock, Callable<V> action) throws Exception {
        ThreadLog.info(log, clock, service + ": старт");
        try {
            V result = action.call();
            stats.record(service, Outcome.SUCCESS);
            ThreadLog.info(log, clock, service + ": готово -> " + result);
            return result;
        } catch (Exception failure) {
            if (isInterruption(failure)) {
                stats.record(service, Outcome.CANCELLED);
                ThreadLog.info(log, clock, service + ": отменён (interrupt)");
            } else {
                stats.record(service, Outcome.FAILED);
                ThreadLog.warn(log, clock, service + ": сбой -> " + failure.getMessage());
            }
            throw failure;
        }
    }

    /**
     * Проверяет, вызвано ли исключение прерыванием потока.
     *
     * @param failure исключение
     * @return {@code true}, если поток прерван или в цепочке причин есть прерывание
     */
    private static boolean isInterruption(Throwable failure) {
        if (Thread.currentThread().isInterrupted()) {
            return true;
        }
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof InterruptedException || current instanceof InterruptedIOException) {
                return true;
            }
        }
        return false;
    }
}
