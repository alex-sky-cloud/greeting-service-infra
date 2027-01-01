package com.example.lifecycle.practice.order;

import com.example.lifecycle.practice.payment.PaymentClient;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Сервис заказов из конспекта.
 *
 * <ul>
 *     <li>конструктор только сохраняет зависимости;</li>
 *     <li>загрузку открытых заказов вызывает снаружи уже через proxy, после шага 9.</li>
 * </ul>
 */
@Service
public class OrderService {

    private final OrderRepository orderRepository;

    private final PaymentClient paymentClient;

    /**
     * Зависимости попадают в {@code final}-поля уже на шаге 4.
     *
     * @param orderRepository доступ к заказам
     * @param paymentClient   клиент платёжного шлюза
     */
    public OrderService(OrderRepository orderRepository, PaymentClient paymentClient) {
        this.orderRepository = orderRepository;
        this.paymentClient = paymentClient;
        BeanSteps.commit("orderService", getClass(), "constructor",
                "OrderRepository type=" + orderRepository.getClass().getSimpleName()
                        + " PaymentClient type=" + paymentClient.getClass().getSimpleName());
    }

    /**
     * Вызов снаружи идёт через proxy, поэтому транзакция {@code readOnly} открывается.
     *
     * @return открытые заказы
     */
    @Transactional(readOnly = true)
    public List<Order> loadOpenOrders() {
        return orderRepository.findOpenOrders();
    }

    /**
     * Запись аудита: какой компонент запустился.
     *
     * @param beanName имя созданного bean
     */
    @Transactional
    public void recordComponentStart(String beanName) {
        BeanSteps.commit("orderService", getClass(), "recordComponentStart",
                "beanName=" + beanName
                        + " paymentClientMaxAttempts=" + paymentClient.getMaxAttempts());
    }
}
