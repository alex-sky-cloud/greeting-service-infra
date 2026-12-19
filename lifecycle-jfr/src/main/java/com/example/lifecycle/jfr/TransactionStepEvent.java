package com.example.lifecycle.jfr;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;

/**
 * Событие JFR на границе транзакции JDBC.
 *
 * <ul>
 *     <li>{@code methodEnter} — вход в {@code @Transactional}-метод, транзакция уже открыта;</li>
 *     <li>{@code beforeCommit} — перед {@code commit} соединения;</li>
 *     <li>{@code afterCommit} — после успешного {@code commit};</li>
 *     <li>{@code afterCompletion} — транзакция закрыта, в {@code detail} статус {@code committed} или {@code rolledBack}.</li>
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
