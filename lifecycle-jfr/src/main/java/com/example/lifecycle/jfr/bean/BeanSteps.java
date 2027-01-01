package com.example.lifecycle.jfr.bean;

/**
 * Этот класс предназначен для того, чтобы показать шаг жизненного цикла bean:
 * конструктор, заполнение свойств, {@code Aware}, инициализация и {@code destroy}.
 *
 * <ul>
 *     <li>{@code BeanSteps.commit()} создаёт объект {@link BeanStepEvent}.
 *     Java Flight Recorder потом читает этот объект;</li>
 *     <li>тот же вызов печатает в консоль сообщение с именем шага и именем bean,
 *     например {@code [lifecycle] constructor  bean=accountServiceImpl}.</li>
 * </ul>
 */
public final class BeanSteps {

    private BeanSteps() {
    }

    /**
     * Фиксирует шаг жизненного цикла.
     *
     * <ul>
     *     <li>параметр {@code beanName} — имя bean в {@code ApplicationContext}, например {@code accountServiceImpl};</li>
     *     <li>параметр {@code beanType} — класс объекта на этом шаге: до proxy это {@code AccountServiceImpl}, после — CGLIB;</li>
     *     <li>параметр {@code step} — имя callback, как в {@link BeanStepEvent};</li>
     *     <li>параметр {@code detail} — уточнение, например тип {@code DataSource} или что создан proxy.</li>
     * </ul>
     *
     * @param beanName имя bean
     * @param beanType класс объекта
     * @param step     имя callback
     * @param detail   уточнение, может быть пустым
     */
    public static void commit(String beanName, Class<?> beanType, String step, String detail) {
        BeanStepEvent event = new BeanStepEvent();
        event.beanName = beanName;
        event.beanType = beanType.getName();
        event.step = step;
        event.detail = detail;
        event.virtualThread = Thread.currentThread().isVirtual();
        event.commit();

        String threadKind = event.virtualThread ? "virtual" : "platform";
        System.out.println("[lifecycle] " + step + "  bean=" + beanName
                + "  type=" + beanType.getSimpleName()
                + "  thread=" + threadKind
                + (detail.isEmpty() ? "" : "  " + detail));
    }
}
