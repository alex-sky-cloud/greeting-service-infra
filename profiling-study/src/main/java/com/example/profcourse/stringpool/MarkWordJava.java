package com.example.profcourse.stringpool;

import org.openjdk.jol.info.ClassLayout;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;

/**
 * Демонстрация заголовка объекта {@code String} через библиотеку JOL.
 * JOL печатает mark word объекта литерала {@code "java"} и объекта {@code new String("java")}.
 * Первая печать идёт до вызова {@code System.identityHashCode}, вторая — после.
 */
public final class MarkWordJava {

    private MarkWordJava() {
    }

    public static void main(String[] args) {


        // ldc загружает объект литерала "java" из string pool.
        String literal = "java";

        // new создаёт второй объект String с тем же текстом.
        String created = new String("java");

        // JOL печатает заголовок обоих объектов до вычисления identity hash code.
        printLayout("created before identityHashCode", created);
        printLayout("literal before identityHashCode", literal);

        // JVM вычисляет identity hash code и записывает его в mark word каждого объекта.
        int createdIdentity = System.identityHashCode(created);
        int literalIdentity = System.identityHashCode(literal);

        System.out.println("identity created: " + createdIdentity + " (hex " + Integer.toHexString(createdIdentity) + ")");
        System.out.println("identity literal: " + literalIdentity + " (hex " + Integer.toHexString(literalIdentity) + ")");
        System.out.println();

        // JOL снова печатает заголовок: теперь в mark word видны те же числа.
        printLayout("created after identityHashCode", created);
        printLayout("literal after identityHashCode", literal);
    }

    private static void printLayout(String title, String text) {
        System.out.println("**** " + title);
        System.out.println(ClassLayout.parseInstance(text).toPrintable());
    }

}
