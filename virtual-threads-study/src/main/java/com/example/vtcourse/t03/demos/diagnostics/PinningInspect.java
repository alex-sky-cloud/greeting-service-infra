package com.example.vtcourse.t03.demos.diagnostics;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PinningInspect {

    private static final String JCMD_BIN = Path.of(System.getProperty("java.home"), "bin", "jcmd").toString();

    private static final String JFR_BIN = Path.of(System.getProperty("java.home"), "bin", "jfr").toString();

    private static final String DUMP_FILE = "threads.json";

    private static final String DIAGNOSTICS_JFR = "diagnostics.jfr";

    public static void main(String[] args) throws Exception {
        try (Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8)) {
            String pid = readPid(args, scanner);

            if (pid == null) {
                return;
            }

            System.out.println();
            System.out.println("сводка планировщика:");
            run(List.of(JCMD_BIN, pid, "Thread.vthread_scheduler"));
            printSchedulerLegend();

            System.out.println();
            System.out.println("дамп потоков:");
            run(List.of(JCMD_BIN, pid, "Thread.dump_to_file", "-format=json", DUMP_FILE));

            Path dump = Path.of(DUMP_FILE);
            if (!Files.exists(dump)) {
                System.out.println("Файл " + DUMP_FILE + " не появился. Процесс " + pid + " уже завершился или pid неверный.");
                return;
            }

            System.out.println();
            System.out.println("поле carrier у закреплённого виртуального потока:");
            printCarrierField(dump);

            System.out.println();
            System.out.println("строки с clinit:");
            printMatchingLines(dump, "clinit");

            System.out.println();
            System.out.print("Когда первый терминал напишет «все заказы завершены», нажмите Enter: ");
            scanner.nextLine();

            if (!Files.exists(Path.of(DIAGNOSTICS_JFR))) {
                System.out.println("Файла " + DIAGNOSTICS_JFR + " ещё нет. Дождитесь конца первого терминала и запустите PinningInspect.java ещё раз.");
                return;
            }

            System.out.println();
            System.out.println("события jdk.VirtualThreadPinned:");
            run(List.of(JFR_BIN, "print", "--events", "jdk.VirtualThreadPinned", "--stack-depth", "10", DIAGNOSTICS_JFR));

            System.out.println();
            System.out.println("сводка pinned-threads:");
            run(List.of(JFR_BIN, "view", "pinned-threads", DIAGNOSTICS_JFR));
        }
    }

    static void printSchedulerLegend() {
        System.out.println();
        System.out.println("как читать сводку ForkJoinPool:");
        System.out.println("Running — планировщик работает, остановку не начали.");
        System.out.println("parallelism — цель: сколько carrier должно быть. Задаёт jdk.virtualThreadScheduler.parallelism.");
        System.out.println("size — сколько carrier сейчас запущено и ещё не завершилось.");
        System.out.println("active — сколько carrier сейчас выполняют задачу или берут её из чужой очереди.");
        System.out.println("running — сколько carrier не стоят в wait или sleep. 0 при одном carrier значит: этот носитель спит или ждёт, задачу при этом не отпустил.");
        System.out.println("steals — сколько задач worker взял не от себя. Каждая задача, которую стартовал carrier, а отправил другой поток, даёт +1.");
        System.out.println("tasks — сколько задач лежит в очередях самих worker. У виртуальных потоков обычно 0: они не fork в локальную очередь.");
        System.out.println("submissions — сколько задач ждут в очереди планировщика и ещё ни разу не стартовали.");
        System.out.println("delayed — сколько задач спят по таймеру. Это sleep после unmount, carrier они не держат.");
    }

    static String readPid(String[] args, Scanner scanner) {
        if (args.length > 0) {
            return checkPid(args[0]);
        }

        System.out.print("Вставьте pid процесса и нажмите Enter: ");
        return checkPid(scanner.nextLine().trim());
    }

    static String checkPid(String pid) {
        if (pid == null || pid.isEmpty()) {
            System.out.println("pid пустой.");
            return null;
        }

        if (!pid.chars().allMatch(Character::isDigit)) {
            System.out.println("Нужны только цифры. Пример: java PinningInspect.java 17908");
            return null;
        }

        return pid;
    }

    static void printCarrierField(Path dump) throws Exception {
        String text = Files.readString(dump, StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile("\"carrier\":\\s*(\\d+)").matcher(text);
        int matches = 0;

        while (matcher.find()) {
            String carrierId = matcher.group(1);
            String carrierName = findThreadNameByTid(text, carrierId);

            System.out.println("\"carrier\": " + carrierId);
            System.out.println(carrierId + " — это javaThreadId одного carrier, не «" + carrierId + " потоков».");

            if (carrierName != null) {
                System.out.println("Этот платформенный поток называется " + carrierName + ".");
            }

            matches++;
        }

        if (matches == 0) {
            System.out.println("(нет совпадений: ни один виртуальный поток сейчас не сидит на carrier)");
            return;
        }

        System.out.println("Таких строк " + matches + ". Столько виртуальных потоков сейчас закреплено на carrier.");
    }

    static String findThreadNameByTid(String dumpText, String tid) {
        Pattern pattern = Pattern.compile("\"tid\":\\s*" + tid + "\\b[\\s\\S]{0,400}?\"name\":\\s*\"([^\"]+)\"");
        Matcher matcher = pattern.matcher(dumpText);

        if (matcher.find()) {
            return matcher.group(1);
        }

        return null;
    }

    static void printMatchingLines(Path file, String fragment) throws Exception {
        int matches = 0;

        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.contains(fragment)) {
                System.out.println(line.trim());
                matches++;
            }
        }

        if (matches == 0) {
            System.out.println("(нет совпадений)");
        }
    }

    static void run(List<String> command) throws Exception {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.inheritIO();
        builder.directory(Path.of(".").toAbsolutePath().toFile());

        int exitCode = builder.start().waitFor();

        if (exitCode != 0) {
            System.out.println("команда завершилась с кодом " + exitCode);
        }
    }
}
