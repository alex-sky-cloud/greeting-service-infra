package ru.interview.loom.lessons.lesson06.examples;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Примеры к уроку 6. Показывают ScopedValue.
 */
class Lesson06ScopedValueExamplesTest {

    private static final ScopedValue<String> USER = ScopedValue.newInstance();

    /**
     * Показывает, что ScopedValue привязан только внутри run().
     * В консоли смотрите isBound(): false до run(), внутри run() значение alice, после run() снова false.
     */
    @Test
    void scopedValueIsBoundOnlyInsideRun() {
        // Печатаем состояние до привязки
        System.out.println("До run(): isBound() = " + USER.isBound());
        System.out.println("До run(): orElse = " + USER.orElse("anonymous"));

        // Пробуем get() без привязки
        try {
            USER.get();
        } catch (NoSuchElementException exception) {
            System.out.println("До run(): get() бросил " + exception.getClass().getSimpleName());
        }

        // Привязываем значение и читаем его внутри run()
        List<String> seen = new ArrayList<>();

        ScopedValue.where(USER, "alice").run(() -> seen.add(USER.get()));

        // Печатаем, что увидели внутри и состояние после
        System.out.println("Внутри run() увидели: " + seen);
        System.out.println("После run(): isBound() = " + USER.isBound());
    }

    /**
     * Показывает call(), который возвращает результат.
     * В консоли смотрите результат: ALICE.
     */
    @Test
    void callReturnsResultOfAction() throws Exception {
        // Привязываем значение и возвращаем результат из call()
        String result = ScopedValue.where(USER, "alice").call(() -> USER.get().toUpperCase());

        // Печатаем результат
        System.out.println("Результат call(): " + result);
    }

    /**
     * Показывает вложенную привязку.
     * В консоли смотрите порядок: alice, bob, снова alice.
     */
    @Test
    void nestedBindingHidesOuterValueOnlyInsideInnerScope() {
        // Объявляем список для записи увиденных значений
        List<String> seen = new ArrayList<>();

        // Привязываем alice, внутри привязываем bob и читаем значение три раза
        ScopedValue.where(USER, "alice").run(() -> {
            seen.add(USER.get());

            ScopedValue.where(USER, "bob").run(() -> seen.add(USER.get()));

            seen.add(USER.get());
        });

        // Печатаем порядок значений
        System.out.println("Увидели по порядку: " + seen);
    }

    /**
     * Показывает, что обычный дочерний поток не видит ScopedValue.
     * В консоли смотрите isBound() в дочернем потоке: false.
     */
    @Test
    void plainChildThreadDoesNotSeeScopedValue() {
        // Объявляем место для результата дочернего потока
        AtomicReference<Boolean> boundInChild = new AtomicReference<>();

        // Привязываем alice и запускаем дочерний поток внутри привязки
        ScopedValue.where(USER, "alice").run(() -> {
            Thread child = Thread.ofVirtual().start(() -> boundInChild.set(USER.isBound()));

            // Ждём дочерний поток
            try {
                child.join();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });

        // Печатаем результат
        System.out.println("В дочернем потоке isBound() = " + boundInChild.get());
        System.out.println("Привязка живёт в потоке, который её создал");
    }
}
