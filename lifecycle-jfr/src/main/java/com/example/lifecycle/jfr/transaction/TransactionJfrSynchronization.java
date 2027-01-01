package com.example.lifecycle.jfr.transaction;

import org.springframework.transaction.support.TransactionSynchronization;

/**
 * Этот класс предназначен для того, чтобы показать {@code commit} и закрытие transaction
 * метода сервиса.
 *
 * <ul>
 *     <li>{@code AccountServiceImpl.findById()} и {@code PaymentServiceImpl.findByAccount()}
 *     регистрируют этот объект внутри метода с {@code @Transactional};</li>
 *     <li>Spring вызывает {@code TransactionJfrSynchronization.beforeCommit()},
 *     {@code TransactionJfrSynchronization.afterCommit()}
 *     и {@code TransactionJfrSynchronization.afterCompletion()} на том же потоке;</li>
 *     <li>эти методы создают объект {@link TransactionStepEvent} через {@code TransactionSteps.commit()}.
 *     Java Flight Recorder потом читает этот объект.</li>
 * </ul>
 */
public class TransactionJfrSynchronization implements TransactionSynchronization {

    private final String methodName;

    /**
     * Запоминает имя метода сервиса, чтобы сообщения на {@code commit}
     * называли тот же метод, что и вход, например {@code PaymentServiceImpl.findByAccount}.
     *
     * @param methodName метод, который открыл транзакцию
     */
    public TransactionJfrSynchronization(String methodName) {
        this.methodName = methodName;
    }

    /**
     * Показывает момент перед {@code commit} соединения {@code DataSource}.
     *
     * Spring вызывает этот метод сам после {@code registerSynchronization()}.
     * Здесь {@code TransactionSteps.commit()} печатает сообщение {@code [tx] beforeCommit}.
     *
     * @param readOnly {@code true}, если транзакция только для чтения
     */
    @Override
    public void beforeCommit(boolean readOnly) {
        TransactionSteps.commit("beforeCommit", methodName, readOnly ? "readOnly" : "readWrite");
    }

    /**
     * Показывает момент сразу после успешного {@code commit}.
     *
     * Spring вызывает этот метод сам. Здесь {@code TransactionSteps.commit()}
     * печатает сообщение {@code [tx] afterCommit}.
     */
    @Override
    public void afterCommit() {
        TransactionSteps.commit("afterCommit", methodName, "");
    }

    /**
     * Показывает, чем закрылась transaction: {@code commit} или {@code rollback}.
     *
     * Spring вызывает этот метод сам в любом исходе.
     * Здесь {@code TransactionSteps.commit()} печатает сообщение {@code [tx] afterCompletion}.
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
