package com.example.lifecycle.practice.order;

import com.example.lifecycle.jfr.bean.BeanSteps;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanNameAware;
import org.springframework.stereotype.Component;

/**
 * Фоновый обработчик outbox из конспекта шага 6.
 *
 * <ul>
 *     <li>имя bean контейнер передаёт сам через {@code OrderOutboxWorker.setBeanName()}
 *     по интерфейсу {@code BeanNameAware};</li>
 *     <li>в код его не записывают строкой.</li>
 * </ul>
 */
@Component
public class OrderOutboxWorker implements BeanNameAware {

    private static final Logger log = LoggerFactory.getLogger(OrderOutboxWorker.class);

    private String beanName;

    @Override
    public void setBeanName(String name) {
        this.beanName = name;
        BeanSteps.commit("orderOutboxWorker", getClass(), "setBeanName",
                "name=" + name);
    }

    /**
     * Пишет в журнал имя bean, полученное на шаге 6.
     *
     * @param batchSize сколько событий обработано
     */
    public void processBatch(int batchSize) {
        log.info("[{}] Обработано событий: {}", beanName, batchSize);
        BeanSteps.commit("orderOutboxWorker", getClass(), "processBatch",
                "beanName=" + beanName + " batchSize=" + batchSize);
    }

    /**
     * @return имя bean, которое передал контейнер
     */
    public String getBeanName() {
        return beanName;
    }
}
