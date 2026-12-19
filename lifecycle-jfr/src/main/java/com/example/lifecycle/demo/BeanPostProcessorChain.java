package com.example.lifecycle.demo;

import org.springframework.aop.Advisor;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.AbstractBeanFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Печатает после старта, какие {@code BeanPostProcessor} вызывает контейнер и в каком порядке.
 *
 * <ul>
 *     <li>порядок списка — это порядок вызова {@code postProcessBeforeInitialization} и
 *     {@code postProcessAfterInitialization} для <b>каждого</b> бина;</li>
 *     <li>по списку видно, почему {@code @PostConstruct} идёт после нашего {@code LifecycleTraceProcessor}:
 *     {@code CommonAnnotationBeanPostProcessor} стоит ниже;</li>
 *     <li>для прокси печатаются advisors: по ним видно, <i>кто</i> обернул бин и <i>зачем</i>.</li>
 * </ul>
 *
 * <p>Зачем {@code @Order(1)}. В приложении два {@code ApplicationRunner}: этот класс и
 * {@link ConcurrentAccountRequests}. Spring Boot вызывает runners по очереди после старта контекста и сортирует их по
 * {@code @Order}: меньшее число идёт раньше. Без аннотации у runner порядок {@code Ordered.LOWEST_PRECEDENCE}, и
 * порядок двух таких runners не гарантирован. Здесь нужно, чтобы цепочка BPP напечаталась до HTTP-запросов и до
 * печати записи JFR, поэтому у этого класса {@code 1}, а у {@code ConcurrentAccountRequests} — {@code 2}.
 * На порядок создания bean и на цепочку {@code BeanPostProcessor} это число не влияет.</p>
 */
@Component
@Order(1)
public class BeanPostProcessorChain implements ApplicationRunner {

    // Имена bean по умолчанию: имя класса с маленькой буквы, для Spring Data — имя интерфейса с маленькой буквы.
    private static final List<String> PROXIED_BEANS =
            List.of("jdbcAccountRepository", "accountServiceImpl", "paymentRepository", "jdbcTemplate");

    private final ConfigurableApplicationContext context;

    /**
     * Сохраняет контекст, чтобы достать из него фабрику бинов.
     *
     * @param context текущий {@code ApplicationContext}
     */
    public BeanPostProcessorChain(ConfigurableApplicationContext context) {
        this.context = context;
    }

    /**
     * Печатает цепочку {@code BeanPostProcessor} и advisors у бинов демонстрации.
     *
     * @param args аргументы командной строки, не используются
     */
    @Override
    public void run(ApplicationArguments args) {
        AbstractBeanFactory factory = (AbstractBeanFactory) context.getBeanFactory();

        System.out.println();
        System.out.println("=== BeanPostProcessor: порядок вызова ===");
        int position = 1;
        for (BeanPostProcessor processor : factory.getBeanPostProcessors()) {
            System.out.println("[bpp] " + position + ". " + processor.getClass().getName());
            position++;
        }

        System.out.println();
        System.out.println("=== Прокси и advisors ===");
        for (String beanName : PROXIED_BEANS) {
            printAdvisors(beanName, context.getBean(beanName));
        }
        System.out.println();
    }

    /**
     * Печатает класс бина и, если это AOP-прокси, его advisors.
     *
     * @param beanName имя бина
     * @param bean     объект из контекста
     */
    private void printAdvisors(String beanName, Object bean) {
        System.out.println("[proxy] " + beanName + "  class=" + bean.getClass().getName());

        // Не прокси: BPP вернули тот же объект, который создал конструктор.
        if (!(bean instanceof Advised advised)) {
            System.out.println("[proxy]     не AOP-прокси");
            return;
        }

        System.out.println("[proxy]     target=" + advised.getTargetSource().getTargetClass().getName());
        for (Advisor advisor : advised.getAdvisors()) {
            System.out.println("[proxy]     advisor=" + advisor.getClass().getName()
                    + "  advice=" + advisor.getAdvice().getClass().getName());
        }
    }
}
