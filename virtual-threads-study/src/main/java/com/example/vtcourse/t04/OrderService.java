package com.example.vtcourse.t04;

/**
 * Готовый класс, менять не нужно.
 * <p>
 * Сервис заказов. Пользователя в параметрах не получает: каждое действие записывает в аудит
 * от имени того, кто выполняет текущий запрос.
 */
public class OrderService {

    private static final long ACTION_MILLIS = 10;

    private final AuditLog audit;

    public OrderService(AuditLog audit) {
        this.audit = audit;
    }

    /** Выполняет действие и пишет его в аудит. */
    public void perform(String action) throws InterruptedException {
        Thread.sleep(ACTION_MILLIS);
        audit.record(action);
    }
}
