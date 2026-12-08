package ru.interview.loom;

import java.util.concurrent.atomic.AtomicBoolean;

public class Main {

    public static void main(String[] args) throws InterruptedException {

        AtomicBoolean seenVirtual = new AtomicBoolean(false);

        Thread start = Thread.ofPlatform()
                .start(
                        () -> seenVirtual.set(
                                Thread.currentThread().isVirtual()
                        )
                );

        start.join();

        boolean equals = seenVirtual.get();
        System.out.println(equals);
    }
}
