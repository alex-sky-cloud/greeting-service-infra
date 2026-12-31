package com.example.lifecycle.jfr;

/**
 * Создаёт объект {@link TransactionStepEvent} и печатает строку в консоль.
 *
 * <ul>
 *     <li>метод {@link #commit()} вызывают сервисы из пакета {@code service.impl} и пользовательский класс {@link TransactionJfrSynchronization};</li>
 *     <li>в записи видны вход в метод с {@code @Transactional} и {@code commit}, без чужих транзакций Flyway.</li>
 * </ul>
 */
public final class TransactionSteps {

    private TransactionSteps() {
    }

    /**
     * Фиксирует фазу транзакции.
     *
     * <ul>
     *     <li>параметр {@code phase} — {@code methodEnter}, {@code beforeCommit}, {@code afterCommit}, {@code afterCompletion};</li>
     *     <li>параметр {@code methodName} — какой метод сервиса открыл транзакцию;</li>
     *     <li>параметр {@code detail} — статус или пустая строка.</li>
     * </ul>
     *
     * @param phase      фаза
     * @param methodName метод сервиса
     * @param detail     уточнение
     */
    public static void commit(String phase, String methodName, String detail) {
        TransactionStepEvent event = new TransactionStepEvent();
        event.phase = phase;
        event.methodName = methodName;
        event.detail = detail;
        event.virtualThread = Thread.currentThread().isVirtual();
        event.commit();

        String threadKind = event.virtualThread ? "virtual" : "platform";
        System.out.println("[tx] " + phase + "  method=" + methodName
                + "  thread=" + threadKind
                + (detail.isEmpty() ? "" : "  " + detail));
    }
}
