# Офисный принтер на BlockingQueue

## Бизнес-задача

Офисные работники отправляют чеки на печать. Каждый работник — это отдельный **`virtual thread`**. Все они запускаются из одного **`ExecutorService`**. Принтер один, поэтому он должен печатать чеки строго по одному. Каждый чек печатается разное время.

## Идея решения

В первом варианте метод `printReceipt` держал **`ReentrantLock`** на всё время печати. Офисный поток ждал, пока принтер освободится. Это лишняя работа для офисного потока.

Теперь офисный поток только кладёт задание в очередь **`LinkedBlockingQueue`** и сразу уходит. Печатает отдельный поток принтера `printer-worker`. Он забирает задания из очереди по одному. Свой **`ReentrantLock`** в коде больше не нужен.

Внутри **`LinkedBlockingQueue`** уже есть две отдельные блокировки **`ReentrantLock`**. Блокировка **`putLock`** защищает запись в хвост очереди. Блокировка **`takeLock`** защищает чтение из головы очереди. Поэтому офисные потоки могут класть задания одновременно с тем, как принтер забирает следующее задание.

## Модель задания на печать

Класс `PrintJob` хранит номер чека, имя отправителя и время печати.

```java
public class PrintJob {

    private final String receiptId;
    private final String senderName;
    private final long printMillis;

    // ...
}
```

Полный код класса смотрите в [PrintJob.java](PrintJob.java).

## Принтер с BlockingQueue

### Очередь с лимитом

Очередь создаётся с ограниченной ёмкостью. Лимит задан константой `DEFAULT_QUEUE_CAPACITY`. Маркер `STOP` нужен для остановки принтера.

```java
public class OfficePrinter implements AutoCloseable {

    public static final int DEFAULT_QUEUE_CAPACITY = 100;

    private static final PrintJob STOP = new PrintJob(STOP_RECEIPT_ID, STOP_SENDER_NAME, STOP_PRINT_MILLIS);

    private final BlockingQueue<PrintJob> queue;

    private final Thread workerThread;

    public OfficePrinter(int queueCapacity) {
        this.queue = new LinkedBlockingQueue<>(queueCapacity);
        this.workerThread = Thread.ofVirtual()
                .name(PRINTER_THREAD_NAME)
                .start(this::processQueue);
    }

    // ...
}
```

Лимит даёт **`backpressure`**. Если очередь заполнена, офисный **`virtual thread`** паркуется в методе `put`. Припаркованный **`virtual thread`** отцепляется от **`carrier thread`**. Поэтому **`carrier thread`** может выполнять другие задачи. Офисный поток продолжит работу, когда в очереди появится место.

Полный код класса смотрите в [OfficePrinter.java](OfficePrinter.java).

### Отправка чека

Офисный поток берёт своё имя, создаёт задание и кладёт его в очередь.

```java
public void printReceipt(String receiptId, long printMillis) throws InterruptedException {
    String senderName = Thread.currentThread().getName();
    PrintJob job = new PrintJob(receiptId, senderName, printMillis);
    // ...
    queue.put(job);
}
```

Метод `put` после добавления задания будит поток принтера, если тот ждал задание.

Полный код класса смотрите в [OfficePrinter.java](OfficePrinter.java).

### Цикл потока принтера

Поток принтера забирает задания методом `take`. Если очередь пуста, поток паркуется на **`Condition`** `notEmpty` внутри очереди. Он не крутится вхолостую и не тратит процессор. Метод `put` вызывает сигнал на `notEmpty`, и поток принтера просыпается.

```java
private void processQueue() {
    try {
        PrintJob job = queue.take();
        // Печатаем задания одно за другим, пока не придёт маркер остановки STOP
        while (job != STOP) {
            print(job);
            job = queue.take();
        }
    }
    // ...
}
```

Цикл не использует `while (true)`. Он заканчивается, когда из очереди приходит маркер `STOP`.

Полный код класса смотрите в [OfficePrinter.java](OfficePrinter.java).

### Остановка принтера

Метод `close` кладёт маркер `STOP` в конец очереди. Все задания, которые пришли раньше, будут напечатаны до маркера. Затем `join` ждёт завершения потока принтера.

```java
@Override
public void close() throws InterruptedException {
    queue.put(STOP);
    workerThread.join();
}
```

Полный код класса смотрите в [OfficePrinter.java](OfficePrinter.java).

## Место вызова

Фабрика задаёт имена офисным **`virtual thread`**: `office-worker-1`, `office-worker-2` и так далее. Фабрика передаётся в `Executors.newThreadPerTaskExecutor`.

```java
ThreadFactory officeFactory = Thread.ofVirtual()
        .name(WORKER_NAME_PREFIX, FIRST_WORKER_NUMBER)
        .factory();
```

Внешний `try` держит принтер. Внутренний `try` держит **`ExecutorService`**. Ресурсы закрываются в обратном порядке. Сначала `close` у **`ExecutorService`** ждёт, пока все офисные потоки отправят чеки. Потом `close` у принтера кладёт `STOP` и ждёт конца печати.

```java
try (OfficePrinter printer = new OfficePrinter(QUEUE_CAPACITY)) {
    try (ExecutorService executor = Executors.newThreadPerTaskExecutor(officeFactory)) {
        for (int jobIndex = 0; jobIndex < PRINT_DURATIONS_MILLIS.size(); jobIndex++) {
            // ...
            executor.submit(() -> sendReceipt(printer, receiptId, durationMillis));
        }
    }
}
```

Полный код класса смотрите в [OfficePrintStarter.java](OfficePrintStarter.java).

## Вывод запуска на JDK 27

Порядок строк может меняться от запуска к запуску. Принтер печатает чеки в том порядке, в котором они попали в очередь.

```text
office-worker-4 отправил чек A-4 в очередь
office-worker-1 отправил чек A-1 в очередь
office-worker-5 отправил чек A-5 в очередь
office-worker-2 отправил чек A-2 в очередь
office-worker-3 отправил чек A-3 в очередь
printer-worker начал печать A-4 от office-worker-4 (100 мс)
printer-worker напечатал A-4
printer-worker начал печать A-1 от office-worker-1 (400 мс)
printer-worker напечатал A-1
printer-worker начал печать A-5 от office-worker-5 (250 мс)
printer-worker напечатал A-5
printer-worker начал печать A-2 от office-worker-2 (150 мс)
printer-worker напечатал A-2
printer-worker начал печать A-3 от office-worker-3 (600 мс)
printer-worker напечатал A-3
```
