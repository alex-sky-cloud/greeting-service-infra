package ru.interview.loom.lessons;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Помощник тестов. Считает, сколько задач работало одновременно.
 */
public final class ConcurrencyMeter {

    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger maxRunning = new AtomicInteger();
    private final AtomicInteger completed = new AtomicInteger();

    /**
     * Создаёт задачу, которая отмечает свой вход и выход и работает заданное время.
     *
     * @param work сколько длится работа задачи
     * @return задача для передачи в код под тестом
     */
    public Runnable task(Duration work) {
        return () -> {
            int now = running.incrementAndGet();
            maxRunning.accumulateAndGet(now, Math::max);
            try {
                Thread.sleep(work);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                running.decrementAndGet();
                completed.incrementAndGet();
            }
        };
    }

    /**
     * Возвращает наибольшее число одновременно работавших задач.
     *
     * @return максимум одновременных задач
     */
    public int maxRunning() {
        return maxRunning.get();
    }

    /**
     * Возвращает число завершённых задач.
     *
     * @return число завершённых задач
     */
    public int completed() {
        return completed.get();
    }
}
