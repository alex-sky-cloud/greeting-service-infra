package com.example.lifecycle.jfr;

import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordingFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/**
 * Читает файл {@code .jfr} и печатает только шаги жизненного цикла bean.
 *
 * <ul>
 *     <li>класс {@code FlightRecorderStartupEvent} — контейнер шага запуска Spring:
 *     шаг {@code spring.context.refresh}, разбор {@code @Configuration},
 *     шаг {@code spring.beans.instantiate} для {@code dataSource}, {@code flyway}, {@code accountServiceImpl};</li>
 *     <li>пользовательский класс {@link BeanStepEvent} — контейнер callback конструктора, {@code BeanPostProcessor}, {@code @PostConstruct};</li>
 *     <li>пользовательский класс {@link TransactionStepEvent} — контейнер входа в метод с {@code @Transactional} и {@code commit};</li>
 *     <li>событие JVM {@code jdk.VirtualThreadStart} — потоки {@code user-1} … {@code user-3};</li>
 *     <li>для каждого события печатаются кадры стека пакетов {@code org.springframework} и {@code com.example.lifecycle}.</li>
 * </ul>
 */
public final class PrintLifecycleRecording {

    private static final String SPRING_STARTUP = "org.springframework.core.metrics.jfr.FlightRecorderStartupEvent";

    private static final String BEAN_STEP = "com.example.lifecycle.jfr.BeanStep";

    private static final String TX_STEP = "com.example.lifecycle.jfr.TransactionStep";

    private static final String VIRTUAL_START = "jdk.VirtualThreadStart";

    private static final int STACK_FRAMES = 8;

    private PrintLifecycleRecording() {
    }

    /**
     * Точка входа для Gradle-задачи {@code printLifecycleJfr}.
     *
     * @param args первый аргумент — путь к файлу {@code .jfr}; если его нет, берётся {@code build/lifecycle.jfr}
     * @throws IOException если файл нельзя прочитать
     */
    public static void main(String[] args) throws IOException {
        Path file = Path.of(args.length == 0 ? "build/lifecycle.jfr" : args[0]);
        print(file);
    }

    /**
     * Читает запись и печатает отфильтрованные события по времени.
     *
     * @param file путь к {@code .jfr}
     * @throws IOException если файла нет или он повреждён
     */
    public static void print(Path file) throws IOException {
        if (!file.toFile().isFile()) {
            System.out.println("Нет файла JFR: " + file.toAbsolutePath());
            System.out.println("Сначала запустите приложение: ./gradlew bootRun");
            return;
        }

        List<RecordedEvent> events = RecordingFile.readAllEvents(file);
        events.sort(Comparator.comparing(RecordedEvent::getStartTime));

        System.out.println();
        System.out.println("=== JFR: жизненный цикл бина ===");
        System.out.println(file.toAbsolutePath());
        System.out.println();

        int startupPrinted = 0;
        int beanPrinted = 0;
        int txPrinted = 0;
        int virtualPrinted = 0;

        for (RecordedEvent event : events) {
            String typeName = event.getEventType().getName();
            if (SPRING_STARTUP.equals(typeName) && printStartup(event)) {
                startupPrinted++;
            } else if (BEAN_STEP.equals(typeName)) {
                printNamed(event, "BEAN");
                beanPrinted++;
            } else if (TX_STEP.equals(typeName)) {
                printNamed(event, "TX");
                txPrinted++;
            } else if (VIRTUAL_START.equals(typeName) && printVirtualStart(event)) {
                virtualPrinted++;
            }
        }

        System.out.println();
        System.out.println("итого: startup=" + startupPrinted
                + "  bean=" + beanPrinted
                + "  tx=" + txPrinted
                + "  virtualStart=" + virtualPrinted);
    }

    /**
     * Печатает шаг запуска Spring, если это общая фаза контекста или шаг {@code spring.beans.instantiate} нужного bean.
     *
     * @param event объект класса {@code FlightRecorderStartupEvent}
     * @return {@code true}, если строка напечатана
     */
    private static boolean printStartup(RecordedEvent event) {
        String name = stringField(event, "name");
        String tags = stringField(event, "tags");
        if (!interestingStartup(name, tags)) {
            return false;
        }
        System.out.println("STARTUP  " + name + (tags.isEmpty() ? "" : "  " + tags));
        String lower = tags.toLowerCase();
        if (name.startsWith("demo.")
                || namedBean(lower, "datasource")
                || namedBean(lower, "accountserviceimpl")
                || namedBean(lower, "flyway")) {
            printStack(event);
        }
        return true;
    }

    /**
     * Печатает своё событие с полями {@code step}/{@code phase}, имя bean или метода, тип.
     *
     * @param event событие
     * @param kind  {@code BEAN} или {@code TX}
     */
    private static void printNamed(RecordedEvent event, String kind) {
        String step = firstNonEmpty(stringField(event, "step"), stringField(event, "phase"));
        String target = firstNonEmpty(stringField(event, "beanName"), stringField(event, "methodName"));
        String type = firstNonEmpty(stringField(event, "beanType"), "");
        String detail = stringField(event, "detail");
        boolean virtual = event.hasField("virtualThread") && event.getBoolean("virtualThread");
        System.out.println(kind + "  " + step + "  " + target
                + (type.isEmpty() ? "" : "  " + simpleName(type))
                + (virtual ? "  virtual" : "  platform")
                + (detail.isEmpty() ? "" : "  " + detail));
        printStack(event);
    }

    /**
     * Печатает старт виртуального потока клиента {@code user-N}.
     *
     * @param event {@code jdk.VirtualThreadStart}
     * @return {@code true}, если это поток демонстрации
     */
    private static boolean printVirtualStart(RecordedEvent event) {
        String threadName = "";
        if (event.hasField("eventThread")) {
            threadName = event.getThread().getJavaName();
        }
        if (threadName == null || !threadName.startsWith("user-")) {
            return false;
        }
        System.out.println("VIRTUAL  start  " + threadName);
        return true;
    }

    /**
     * Оставляет фазы контейнера и шаг {@code spring.beans.instantiate} bean демонстрации.
     *
     * @param name имя шага {@code ApplicationStartup}
     * @param tags строка тегов {@code beanName=...,beanType=...}
     * @return {@code true}, если шаг нужен в разборе
     */
    private static boolean interestingStartup(String name, String tags) {
        if (name.startsWith("demo.")) {
            return true;
        }
        if (name.equals("spring.context.refresh")
                || name.equals("spring.context.config-classes.parse")
                || name.equals("spring.context.beans.post-process")
                || name.equals("spring.context.beandef-registry.post-process")) {
            return true;
        }
        if (!name.equals("spring.beans.instantiate") && !name.equals("spring.beans.smart-initialize")) {
            return false;
        }
        String lower = tags.toLowerCase();
        return namedBean(lower, "accountserviceimpl")
                || namedBean(lower, "jdbcaccountrepository")
                || namedBean(lower, "accountcontroller")
                || namedBean(lower, "paymentserviceimpl")
                || namedBean(lower, "paymentrepository")
                || namedBean(lower, "paymentcontroller")
                || namedBean(lower, "entitymanagerfactory")
                || namedBean(lower, "datasourceprobeconfig")
                || namedBean(lower, "jdbctemplate")
                || namedBean(lower, "transactionmanager")
                || namedBean(lower, "flywayinitializer")
                || namedBean(lower, "datasource")
                || namedBean(lower, "flyway")
                || lower.contains("datasourceconfiguration$hikari")
                || lower.contains("datasourceautoconfiguration")
                || lower.contains("flywayautoconfiguration")
                || lower.contains("datasourcetransactionmanagerautoconfiguration")
                || lower.contains("hibernatejpaconfiguration");
    }

    /**
     * Проверяет тег {@code beanName} без ложных совпадений вроде {@code dataSourceHealth}.
     *
     * @param tagsLower теги в нижнем регистре
     * @param beanName  имя bean в нижнем регистре
     * @return {@code true}, если это именно этот bean
     */
    private static boolean namedBean(String tagsLower, String beanName) {
        String prefix = "beanname=" + beanName;
        if (!tagsLower.contains(prefix)) {
            return false;
        }
        int index = tagsLower.indexOf(prefix);
        int after = index + prefix.length();
        if (after >= tagsLower.length()) {
            return true;
        }
        char next = tagsLower.charAt(after);
        return next == ',' || next == ' ' || next == ';';
    }

    /**
     * Печатает кадры {@code org.springframework} и {@code com.example.lifecycle}.
     *
     * @param event событие со стеком
     */
    private static void printStack(RecordedEvent event) {
        RecordedStackTrace stack = event.getStackTrace();
        if (stack == null) {
            return;
        }
        int printed = 0;
        for (RecordedFrame frame : stack.getFrames()) {
            if (printed >= STACK_FRAMES) {
                break;
            }
            RecordedMethod method = frame.getMethod();
            if (method == null || method.getType() == null) {
                continue;
            }
            String className = method.getType().getName();
            if (!className.startsWith("org.springframework") && !className.startsWith("com.example.lifecycle")) {
                continue;
            }
            System.out.println("         " + simpleName(className) + "." + method.getName());
            printed++;
        }
    }

    /**
     * Читает строковое поле, если оно есть.
     *
     * @param event событие
     * @param field имя поля
     * @return значение или пустая строка
     */
    private static String stringField(RecordedEvent event, String field) {
        if (!event.hasField(field)) {
            return "";
        }
        Object value = event.getValue(field);
        if (value == null) {
            return "";
        }
        if (value instanceof char[] chars) {
            return new String(chars);
        }
        return value.toString();
    }

    /**
     * Возвращает первое непустое значение.
     *
     * @param first  первое
     * @param second запасное
     * @return выбранная строка
     */
    private static String firstNonEmpty(String first, String second) {
        return first.isEmpty() ? second : first;
    }

    /**
     * Короткое имя класса без пакета и суффикса CGLIB.
     *
     * @param typeName полное имя
     * @return простое имя
     */
    private static String simpleName(String typeName) {
        int cut = typeName.lastIndexOf('.');
        String simple = cut < 0 ? typeName : typeName.substring(cut + 1);
        int proxy = simple.indexOf("$$");
        return proxy < 0 ? simple : simple.substring(0, proxy);
    }
}
