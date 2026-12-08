package ru.interview.loom;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class Main {

    public static void main(String[] args) throws InterruptedException {

        Thread studyThread = Thread.ofVirtual()
                .name("Virtual-study")
                .start(() -> {
                            System.out.println("getName() carrier Thread:  " + Thread.currentThread().getName());
                            System.out.println("name of virtualThread: " + Thread.currentThread());
                        }
                );

        studyThread.join();

        System.out.println("after join: " + studyThread);


    }
}
