package com.example.vtcourse.t03.demos.pluginload;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PluginLoadPinningDemo {

    private static final long START = System.currentTimeMillis();

    private static final long REMOTE_JAR_MILLIS = 300;

    private static final long HEALTH_CHECK_DELAY_MILLIS = 100;

    private static final String CHECKOUT_CLASS = PluginLoadPinningDemo.class.getName() + "$Checkout";

    private static final String DISCOUNT_RULE_CLASS = PluginLoadPinningDemo.class.getName() + "$DiscountRule";

    // класс плагина: правило скидки
    public static class DiscountRule {

        public int percent() {
            return 10;
        }
    }

    // класс плагина: оформление заказа, при первом вызове делает new DiscountRule()
    public static class Checkout implements Runnable {

        @Override
        public void run() {
            // первое обращение к DiscountRule: JVM вызывает loadClass в этом виртуальном потоке
            int percent = new DiscountRule().percent();

            log("скидка " + percent + "%");
        }
    }

    // ClassLoader плагина: классы Checkout и DiscountRule лежат в удалённом JAR
    static class RemoteJarClassLoader extends ClassLoader {

        RemoteJarClassLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(CHECKOUT_CLASS) && !name.equals(DISCOUNT_RULE_CLASS)) {
                return super.loadClass(name, resolve);
            }

            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);

                if (loaded != null) {
                    return loaded;
                }

                if (name.equals(DISCOUNT_RULE_CLASS)) {
                    log("ClassLoader: качаю DiscountRule из удалённого JAR");

                    // скачивание класса по сети
                    sleep(REMOTE_JAR_MILLIS);
                }

                byte[] bytes = readBytes(name);

                return defineClass(name, bytes, 0, bytes.length);
            }
        }

        private byte[] readBytes(String name) throws ClassNotFoundException {
            String path = name.replace('.', '/') + ".class";

            try (InputStream input = getParent().getResourceAsStream(path)) {
                if (input == null) {
                    throw new ClassNotFoundException(name);
                }

                return input.readAllBytes();
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        ClassLoader loader = new RemoteJarClassLoader(PluginLoadPinningDemo.class.getClassLoader());

        // Checkout загружает ClassLoader плагина, поэтому и DiscountRule JVM попросит у него
        Runnable checkout = (Runnable) loader
                .loadClass(CHECKOUT_CLASS)
                .getDeclaredConstructor()
                .newInstance();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // виртуальный поток checkout-1 считает скидку через плагин
            executor.submit(() -> runNamed("checkout-1", checkout));

            Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

            // виртуальный поток health-check показывает, свободен ли carrier
            executor.submit(() -> runNamed("health-check", () -> log("health-check ответил")));
        }
    }

    static void runNamed(String name, Runnable action) {
        Thread.currentThread().setName(name);

        action.run();
    }

    // public: Checkout загружен другим ClassLoader и для JVM лежит в другом runtime-пакете
    public static void log(String message) {
        long elapsed = System.currentTimeMillis() - START;

        System.out.println(elapsed + " ms, " + Thread.currentThread().getName() + ": " + message);
    }

    static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
