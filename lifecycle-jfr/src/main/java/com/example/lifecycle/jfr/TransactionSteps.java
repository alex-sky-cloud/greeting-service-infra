package com.example.lifecycle.jfr;

/**
 * Пишет событие {@link TransactionStepEvent} и строку в консоль.
 *
 * <ul>
 *     <li>вызов только из сервисов {@code service.impl} и {@link TransactionJfrSynchronization};</li>
 *     <li>так в записи видны вход в {@code @Transactional} и {@code commit}, без чужих транзакций Flyway.</li>
 * </ul>
 */
public final class TransactionSteps {

    private TransactionSteps() {
    }

    /**
     * Фиксирует фазу транзакции.
     *
     * <ul>
     *     <li>{@code phase} — {@code methodEnter}, {@code beforeCommit}, {@code afterCommit}, {@code afterCompletion};</li>
     *     <li>{@code methodName} — какой метод сервиса открыл транзакцию;</li>
     *     <li>{@code detail} — статус или пустая строка.</li>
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
