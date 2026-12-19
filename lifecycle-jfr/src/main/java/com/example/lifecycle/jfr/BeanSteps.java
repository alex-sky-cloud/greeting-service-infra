package com.example.lifecycle.jfr;

/**
 * Пишет событие {@link BeanStepEvent} и строку в консоль.
 *
 * <ul>
 *     <li>запись идёт только если вызвали этот метод: лишние бины в JFR не попадают;</li>
 *     <li>поле {@code virtualThread} показывает, виртуальный ли текущий поток;</li>
 *     <li>строка {@code [lifecycle]} дублирует событие, если файл {@code .jfr} ещё не открывали.</li>
 * </ul>
 */
public final class BeanSteps {

    private BeanSteps() {
    }

    /**
     * Фиксирует шаг жизненного цикла.
     *
     * <ul>
     *     <li>{@code beanName} — имя бина в {@code ApplicationContext}, например {@code accountServiceImpl};</li>
     *     <li>{@code beanType} — класс объекта на этом шаге: до прокси это {@code AccountServiceImpl}, после — CGLIB;</li>
     *     <li>{@code step} — имя колбэка, как в {@link BeanStepEvent};</li>
     *     <li>{@code detail} — уточнение, например тип {@code DataSource} или «прокси создан».</li>
     * </ul>
     *
     * @param beanName имя бина
     * @param beanType класс объекта
     * @param step     имя колбэка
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
