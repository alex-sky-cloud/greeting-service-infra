package com.example.lifecycle;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Переводит {@code System.out} и {@code System.err} на UTF-8.
 *
 * <ul>
 *     <li>на Windows JVM по умолчанию пишет в консоль кодовой страницей системы, даже если файлы проекта в UTF-8;</li>
 *     <li>консоль IntelliJ читает UTF-8, и кириллица превращается в {@code �};</li>
     *     <li>вызов нужен до любой печати, в том числе до {@code SpringApplication.run()}
     *     в {@code org.springframework.boot.SpringApplication}.</li>
 * </ul>
 */
public final class ConsoleUtf8 {

    private ConsoleUtf8() {
    }

    /**
     * Подменяет стандартные потоки на UTF-8 без смены JVM-флагов.
     *
     * <ul>
     *     <li>срабатывает и из IDE, и из {@code gradle bootRun};</li>
     *     <li>флаги {@code -Dstdout.encoding=UTF-8} при этом не обязательны, но не мешают.</li>
     * </ul>
     */
    public static void install() {

        System.setOut(
                new PrintStream(
                        new FileOutputStream(FileDescriptor.out),
                        true,
                        StandardCharsets.UTF_8
                )
        );

        System.setErr(
                new PrintStream(
                        new FileOutputStream(FileDescriptor.err),
                        true,
                        StandardCharsets.UTF_8
                )
        );
    }
}
