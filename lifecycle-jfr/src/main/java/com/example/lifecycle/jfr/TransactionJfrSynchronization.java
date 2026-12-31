package com.example.lifecycle.jfr;

import org.springframework.transaction.support.TransactionSynchronization;

/**
 * Callback текущей transaction Spring: {@code commit} и завершение.
 *
 * <ul>
 *     <li>объект регистрирует сервис из пакета {@code service.impl} внутри метода с {@code @Transactional};</li>
 *     <li>Spring вызывает методы {@code beforeCommit()}, {@code afterCommit()} и {@code afterCompletion()} на том же потоке;</li>
 *     <li>JFR сам эти callback не пишет, поэтому объект {@link TransactionStepEvent} создаётся здесь.</li>
 * </ul>
 */
public class TransactionJfrSynchronization implements TransactionSynchronization {

    private final String methodName;

    /**
     * Привязывает callback к имени метода сервиса.
     *
     * @param methodName метод, который открыл транзакцию, например {@code AccountServiceImpl.findById}
     */
    public TransactionJfrSynchronization(String methodName) {
        this.methodName = methodName;
    }

    /**
     * Вызывается перед {@code commit} соединения {@code DataSource}.
     *
     * @param readOnly {@code true}, если транзакция только для чтения
     */
    @Override
    public void beforeCommit(boolean readOnly) {
        TransactionSteps.commit("beforeCommit", methodName, readOnly ? "readOnly" : "readWrite");
    }

    /**
     * Вызывается после успешного {@code commit}.
     */
    @Override
    public void afterCommit() {
        TransactionSteps.commit("afterCommit", methodName, "");
    }

    /**
     * Вызывается, когда транзакция закрыта.
     *
     * <ul>
     *     <li>{@link #STATUS_COMMITTED} — {@code commit} прошёл;</li>
     *     <li>{@link #STATUS_ROLLED_BACK} — был {@code rollback}.</li>
     * </ul>
     *
     * @param status код завершения Spring
     */
    @Override
    public void afterCompletion(int status) {
        String detail = status == STATUS_COMMITTED ? "committed" : "rolledBack";
        TransactionSteps.commit("afterCompletion", methodName, detail);
    }
}
