package com.example.lifecycle.jfr.transaction;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;

/**
 * Класс, который хранит одно событие границы транзакции в конкретный момент времени.
 * Событие инициирует пользовательский класс {@link TransactionSteps}. Этот объект потом читает Java Flight Recorder.
 *
 * <ul>
 *     <li>значение {@code methodEnter} в поле {@code phase} — вход в метод с {@code @Transactional}, транзакция уже открыта;</li>
 *     <li>значение {@code beforeCommit} — перед {@code commit} соединения;</li>
 *     <li>значение {@code afterCommit} — после успешного {@code commit};</li>
 *     <li>значение {@code afterCompletion} — транзакция закрыта, в поле {@code detail} статус {@code committed} или {@code rolledBack}.</li>
 * </ul>
 */
@Name("com.example.lifecycle.jfr.TransactionStep")
@Label("Service transaction")
@Category({"Lifecycle Demo", "Transaction"})
@Description("Transaction around a @Transactional service method")
@StackTrace(true)
public class TransactionStepEvent extends Event {

    @Label("Phase")
    public String phase;

    @Label("Method")
    public String methodName;

    @Label("Detail")
    public String detail;

    @Label("Virtual thread")
    public boolean virtualThread;
}
