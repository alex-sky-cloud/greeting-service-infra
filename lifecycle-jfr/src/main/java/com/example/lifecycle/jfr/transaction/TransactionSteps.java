package com.example.lifecycle.jfr.transaction;

/**
 * Этот класс предназначен для того, чтобы показать границу transaction метода сервиса:
 * вход в метод с {@code @Transactional}, {@code commit} и закрытие.
 *
 * <ul>
 *     <li>{@code TransactionSteps.commit()} создаёт объект {@link TransactionStepEvent}.
 *     Java Flight Recorder потом читает этот объект;</li>
 *     <li>тот же вызов печатает в консоль сообщение с фазой и именем метода,
 *     например {@code [tx] methodEnter  method=AccountServiceImpl.findById};</li>
 *     <li>{@code AccountServiceImpl.findById()} и {@code PaymentServiceImpl.findByAccount()}
 *     вызывают {@code TransactionSteps.commit()} на входе в метод;</li>
 *     <li>{@code TransactionJfrSynchronization.beforeCommit()},
 *     {@code TransactionJfrSynchronization.afterCommit()}
 *     и {@code TransactionJfrSynchronization.afterCompletion()}
 *     вызывают {@code TransactionSteps.commit()} на границах {@code commit}.</li>
 * </ul>
 */
public final class TransactionSteps {

    private TransactionSteps() {
    }

    /**
     * Показывает одну фазу transaction метода сервиса.
     *
     * <ul>
     *     <li>создаёт объект {@link TransactionStepEvent}. Java Flight Recorder потом читает этот объект;</li>
     *     <li>печатает сообщение с фазой и именем метода,
     *     например {@code [tx] methodEnter  method=PaymentServiceImpl.findByAccount};</li>
     *     <li>параметр {@code phase} — {@code methodEnter} на входе в метод сервиса,
     *     {@code beforeCommit}, {@code afterCommit}, {@code afterCompletion} на границах {@code commit};</li>
     *     <li>параметр {@code methodName} — какой метод сервиса открыл транзакцию;</li>
     *     <li>параметр {@code detail} — номер счёта, {@code readOnly} или {@code committed}.</li>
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
