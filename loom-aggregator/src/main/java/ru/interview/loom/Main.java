package ru.interview.loom;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Main {

    public static void main(String[] args) throws InterruptedException {

        int threadCount = 1_000;

        List<Thread> threads = new ArrayList<>(threadCount);

        Set<String> carriers = ConcurrentHashMap.newKeySet();

        for (int i = 0; i < threadCount; i++) {

            threads.add(
                    Thread.ofVirtual()
                            .start(
                                    () -> {
                                        String nameCarrierThread = Thread.currentThread().toString();
                                        carriers.add(
                                                nameCarrierThread.substring(
                            //+ 1 сдвигает начало подстроки на один символ вправо, чтобы в результат не попал символ '@'
                                                        ( nameCarrierThread.indexOf('@') + 1)
                                                )
                                        );
                                    }
                            )
            );
        }

        for(Thread thread : threads) {
            // Заставляет поток main ждать завершения каждого виртуального потока,
            // чтобы main не закончился раньше, чем виртуальные потоки добавят carrier в коллекцию carriers
            thread.join();
        }

        System.out.println("virtual threads: " + threadCount);
        System.out.println("carrier threads: " + carriers.size());
        System.out.println("carrier threads меньше, чем virtual threads: " + (carriers.size() < threadCount));

    }
}
