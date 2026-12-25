package com.example.pinninglab;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Лаборатория pinning: сервис отчётов, который печатает PDF через стороннюю библиотеку.
 *
 * <ul>
 *     <li>условия задач — {@code docs/virtual-threads-course/03-locks-pinning-additional-tasks.md};</li>
 *     <li>пакет {@code thirdparty.pdf} изображает чужую библиотеку: её код в задачах менять не нужно;</li>
 *     <li>у планировщика виртуальных потоков два carrier: {@code jdk.virtualThreadScheduler.parallelism=2} в {@code build.gradle}.</li>
 * </ul>
 */
@SpringBootApplication
public class PinningLabApplication {

    /**
     * Запускает Spring Boot на порту 8091.
     *
     * @param args аргументы командной строки
     */
    public static void main(String[] args) {
        SpringApplication.run(PinningLabApplication.class, args);
    }
}
