package ru.interview.loom.lessons;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Помощник тестов. Запоминает, где работали задачи: в виртуальном потоке или в платформенном.
 */
public final class VirtualThreadAudit {

    private final AtomicInteger seenOutsideVirtualThread = new AtomicInteger();

    /**
     * Оборачивает задачу так, что перед её запуском проверяется вид потока.
     *
     * @param task задача, за потоком которой нужно следить
     * @return задача для передачи в код под тестом
     */
    public Runnable audited(Runnable task) {
        return () -> {
            if (!Thread.currentThread().isVirtual()) {
                seenOutsideVirtualThread.incrementAndGet();
            }
            task.run();
        };
    }

    /**
     * Говорит, все ли задачи работали в виртуальных потоках.
     *
     * @return {@code true}, если ни одна задача не работала в платформенном потоке
     */
    public boolean allTasksWereVirtual() {
        return seenOutsideVirtualThread.get() == 0;
    }
}
