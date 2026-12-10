package ru.interview.loom;

import java.util.List;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

public class Main {

    public static void main(String[] args) {
        ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

        Thread first = factory.newThread(() -> { });
        Thread second = factory.newThread(() -> { });

        System.out.println("первый поток: " + first.getName() + ", состояние " + first.getState());
        System.out.println("второй поток: " + second.getName() + ", состояние " + second.getState());
    }
}
