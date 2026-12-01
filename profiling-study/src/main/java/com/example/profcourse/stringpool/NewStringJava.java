package com.example.profcourse.stringpool;

import java.util.ArrayList;
import java.util.List;

/**
 * Демонстрация строки {@code String s = new String("java")}.
 * Литерал попадает в пул, оператор {@code new} создаёт второй объект {@code String}.
 * Экземпляр {@code demo} держит обе ссылки, чтобы дамп кучи их показал.
 * Аргумент {@code hold} не даёт процессу завершиться, пока снимается дамп.
 */
public final class NewStringJava {

    // Поле created держит ссылку на объект new String("java"), чтобы сборщик мусора не удалил этот объект и его было видно в куче.
    private final String created;

    // Поле literal держит ссылку на объект литерала "java", чтобы сборщик мусора не удалил этот объект и его было видно в куче.
    private final String literal;

    private static NewStringJava demo;

    private NewStringJava(String created, String literal) {
        this.created = created;
        this.literal = literal;
    }

    public static void main(String[] args) throws InterruptedException {
        

        // ldc загружает литерал. new создаёт второй объект и получает литерал в конструктор.
        String s = new String("java");

        demo = new NewStringJava(s, "java");

        System.out.println("created == literal: " + (demo.created == demo.literal));
        System.out.println("created.intern() == literal: " + (demo.created.intern() == demo.literal));
        System.out.println("identity created: " + System.identityHashCode(demo.created));
        System.out.println("identity literal: " + System.identityHashCode(demo.literal));

        if (args.length > 0 && "hold".equals(args[0])) {
            Thread.sleep(180_000L);
        }
    }
}
