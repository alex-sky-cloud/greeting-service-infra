# Урок 2. Способы создать **virtual thread**

После урока вы сможете создать **virtual thread** тремя способами и запустить пачку задач через **executor**. Вы научитесь давать потокам имена.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson02-teoriya)
  - [builder и метод start](#lesson02-builder-i-metod-start)
  - [Метод unstarted](#lesson02-metod-unstarted)
  - [Имя потока](#lesson02-imya-potoka)
  - [Короткий способ](#lesson02-korotkiy-sposob)
  - [factory](#lesson02-factory)
  - [Один поток на задачу в executor](#lesson02-odin-potok-na-zadachu-v-executor)
  - [close ждёт все задачи](#lesson02-close-zhdet-vse-zadachi)
  - [Имена в executor](#lesson02-imena-v-executor)
- [Выводы](#lesson02-vyvody)
- [Ссылки](#lesson02-ssylki)
- [Пример в тестах](#lesson02-primer-v-testakh)
- [Задание](#lesson02-zadanie)
  - [Ситуация](#lesson02-zadanie-situatsiya)
  - [Что нужно написать](#lesson02-zadanie-chto-napisat)
  - [Как проверить](#lesson02-zadanie-kak-proverit)
  - [Подсказка](#lesson02-zadanie-podskazka)

<a id="lesson02-teoriya"></a>
## Теория

<a id="lesson02-builder-i-metod-start"></a>
### **builder** и метод `start`

Основной способ это **builder** `Thread.ofVirtual()`. Метод `start` создаёт поток и сразу запускает его.

```java
public static void main(String[] args) throws InterruptedException {
    AtomicBoolean executed = new AtomicBoolean();
    Thread thread = Thread.ofVirtual().start(() -> executed.set(true));
    thread.join();

    System.out.println("задача выполнена: " + executed.get());
    System.out.println("isVirtual(): " + thread.isVirtual());
}
```

Вывод:

```text
задача выполнена: true
isVirtual(): true
```

<a id="lesson02-metod-unstarted"></a>
### Метод `unstarted`

Метод `unstarted` создаёт поток без запуска. Такой поток ждёт вызова `start()` и находится в состоянии `NEW`.

```java
public static void main(String[] args) throws InterruptedException {
    AtomicBoolean executed = new AtomicBoolean();
    Thread thread = Thread.ofVirtual().unstarted(() -> executed.set(true));

    System.out.println("состояние до start(): " + thread.getState());
    System.out.println("задача выполнена:    " + executed.get());

    thread.start();
    thread.join();
    System.out.println("после start() и join(), задача выполнена: " + executed.get());
}
```

Вывод:

```text
состояние до start(): NEW
задача выполнена:    false
после start() и join(), задача выполнена: true
```

<a id="lesson02-imya-potoka"></a>
### Имя потока

**builder** умеет задавать имя. Имя помогает читать логи и **thread dump**.

```java
public static void main(String[] args) throws InterruptedException {
    Thread thread = Thread.ofVirtual().name("report-worker").start(() -> { });
    thread.join();

    System.out.println("имя потока: " + thread.getName());
}
```

Вывод:

```text
имя потока: report-worker
```

<a id="lesson02-korotkiy-sposob"></a>
### Короткий способ

Для простых случаев есть короткий способ. Метод `Thread.startVirtualThread` создаёт и запускает **virtual thread** без **builder**.

```java
public static void main(String[] args) throws InterruptedException {
    Thread thread = Thread.startVirtualThread(() -> { });
    thread.join();

    System.out.println("isVirtual(): " + thread.isVirtual());
}
```

Вывод:

```text
isVirtual(): true
```

<a id="lesson02-factory"></a>
### **factory**

Когда нужно много потоков с одинаковыми настройками, **builder** превращают в **factory**. Метод `name` с двумя параметрами добавляет к имени счётчик.

- Первый параметр это начало имени.
- Второй параметр это первый номер.

```java
public static void main(String[] args) {
    ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

    Thread first = factory.newThread(() -> { });
    Thread second = factory.newThread(() -> { });

    System.out.println("первый поток: " + first.getName() + ", состояние " + first.getState());
    System.out.println("второй поток: " + second.getName() + ", состояние " + second.getState());
}
```

Вывод:

```text
первый поток: worker-0, состояние NEW
второй поток: worker-1, состояние NEW
```

**factory** только создаёт потоки. Запускать их нужно самому, поэтому состояние первого потока осталось `NEW`.

<a id="lesson02-odin-potok-na-zadachu-v-executor"></a>
### Один поток на задачу в **executor**

Третий способ это **executor**, который запускает новый **virtual thread** на каждую задачу. Его создаёт `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача получает свой собственный поток.

```java
public static void main(String[] args) throws Exception {
    List<Future<Long>> futures = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int index = 0; index < 5; index++) {
            futures.add(executor.submit(() -> Thread.currentThread().threadId()));
        }
    }

    List<Long> threadIds = new ArrayList<>();
    for (Future<Long> future : futures) {
        threadIds.add(future.get());
    }
    System.out.println("идентификаторы потоков: " + threadIds);
    System.out.println("разных идентификаторов: " + new HashSet<>(threadIds).size());
}
```

Вывод:

```text
идентификаторы потоков: [25, 27, 28, 29, 30]
разных идентификаторов: 5
```

Номера идентификаторов потоков зависят от запуска.

![Три способа создать virtual thread, все ведут к новому virtual thread](images/lesson02-three-ways.png)

*Все три способа создают новый **virtual thread**.*

Идентификаторы потоков у разных задач разные.

![Executor запускает новый virtual thread на каждую задачу, идентификаторы разные](images/lesson02-one-thread-per-task.png)

*Каждая задача получает свой собственный **virtual thread**.*

<a id="lesson02-close-zhdet-vse-zadachi"></a>
### `close` ждёт все задачи

**executor** нужно закрывать, а удобнее всего писать `try` с ресурсами. Метод `close()` ждёт, пока завершатся все задачи.

```java
public static void main(String[] args) {
    AtomicBoolean finished = new AtomicBoolean();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        executor.submit(() -> {
            Thread.sleep(300);
            finished.set(true);
            return null;
        });
    }

    // close() вернулся только после завершения задачи
    System.out.println("задача завершена к моменту выхода из try: " + finished.get());
}
```

Вывод:

```text
задача завершена к моменту выхода из try: true
```

![Метод close ждёт, пока завершатся все задачи executor](images/lesson02-close-waits.png)

*Метод `close` ждёт, пока завершатся все задачи **executor**.*

<a id="lesson02-imena-v-executor"></a>
### Имена в **executor**

Если нужны имена потоков в **executor**, передайте ему **factory** через `Executors.newThreadPerTaskExecutor`.

```java
public static void main(String[] args) throws Exception {
    ThreadFactory factory = Thread.ofVirtual().name("news-", 0).factory();
    try (ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)) {
        String name = executor.submit(() -> Thread.currentThread().getName()).get();

        System.out.println("имя потока задачи: " + name);
    }
}
```

Вывод:

```text
имя потока задачи: news-0
```

Так сделан проект loom-aggregator. В классе `StructuredReportService` стоят **factory** с префиксами `report-` и `news-`, и поэтому в логах видны понятные имена.

[↑ К оглавлению](#toc)

<a id="lesson02-vyvody"></a>
## Выводы

- Основной способ создать **virtual thread** это **builder** `Thread.ofVirtual()`.
- Метод `Thread.startVirtualThread` делает то же самое без **builder**.
- `Executors.newVirtualThreadPerTaskExecutor()` запускает новый **virtual thread** на каждую задачу.
- **factory** задаёт общие настройки, например имена со счётчиком, но сама потоки не запускает.
- Метод `close()` у **executor** ждёт завершения всех задач.

[↑ К оглавлению](#toc)

<a id="lesson02-ssylki"></a>
## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Javadoc класса Thread](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html)
- [Javadoc класса Executors](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Executors.html)
- [Руководство Oracle по virtual threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

[↑ К оглавлению](#toc)

<a id="lesson02-primer-v-testakh"></a>
## Пример в тестах

Примеры лежат в классе `Lesson02ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson02/examples/Lesson02ExamplesTest.java`.

Тесты идут в порядке теории. Это `builderCreatesAndStartsThread`, `unstartedThreadWaitsForStart`, `builderSetsName`, `shortcutStartsVirtualThread`, `factoryNumbersThreads`, `executorStartsNewVirtualThreadForEveryTask`, `executorCloseWaitsForTasks` и `executorWithFactoryUsesItsNames`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson02.examples.Lesson02ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

[↑ К оглавлению](#toc)

<a id="lesson02-zadanie"></a>
## Задание

<a id="lesson02-zadanie-situatsiya"></a>
### Ситуация

Урок 2 показал три способа создать **virtual thread** и четвёртый способ запустить пачку задач. Способ первый: **builder** `Thread.ofVirtual()`. Способ второй: короткий метод `Thread.startVirtualThread`. Способ третий: **factory** типа `ThreadFactory`, которая создаёт потоки по одному. Способ четвёртый: **executor** `Executors.newVirtualThreadPerTaskExecutor()`.

В задании на каждый способ есть свой маленький класс. В каждом классе один метод. Так вы пробуете все четыре способа руками.

<a id="lesson02-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать четыре класса. Все четыре лежат в папке `src/main/java/ru/interview/loom/lessons/lesson02/`. Пакет у всех `ru.interview.loom.lessons.lesson02`.

- Класс `VirtualThreadCreation`. Метод `public Thread startNamed(String name, Runnable task)` создаёт и запускает **virtual thread** через **builder** `Thread.ofVirtual()`. Поток получает имя `name` и выполняет `task`. Метод возвращает запущенный поток.
- Класс `ShortcutVirtualThreadStarter`. Метод `public Thread startWithShortcut(Runnable task)` запускает **virtual thread** методом `Thread.startVirtualThread`. Метод возвращает запущенный поток.
- Класс `VirtualThreadFactories`. Метод `public ThreadFactory numberedFactory(String prefix)` возвращает **factory** для **virtual threads**. Первый поток получает имя `prefix` и номер `0`. Второй поток получает имя `prefix` и номер `1`. Для `prefix`, равного `worker-`, имена будут `worker-0` и `worker-1`. **factory** не запускает потоки. Созданный поток остаётся в состоянии `NEW`. Это состояние значит, что поток создан, но ещё не запущен.
- Класс `ExecutorVirtualThreadRunner`. Метод `public List<Boolean> runInExecutor(int taskCount) throws InterruptedException, ExecutionException` запускает `taskCount` задач через `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача возвращает `Thread.currentThread().isVirtual()`. Метод возвращает список этих ответов в порядке запуска задач. Для нуля задач список пустой.

Другие классы и тесты менять не нужно.

<a id="lesson02-zadanie-kak-proverit"></a>
### Как проверить

Для каждого класса есть свой тест. Все тесты лежат в папке `src/test/java/ru/interview/loom/lessons/lesson02/`.

- `Lesson02ExerciseTest` проверяет `VirtualThreadCreation`. Тест запускает поток с именем `report-worker` и ждёт его. Поток должен быть виртуальным, носить это имя и выполнить переданную задачу.
- `Lesson02ShortcutExerciseTest` проверяет `ShortcutVirtualThreadStarter`. Поток должен быть виртуальным и выполнить переданную задачу.
- `Lesson02FactoryExerciseTest` проверяет `VirtualThreadFactories`. Тест просит у **factory** два потока с `prefix`, равным `worker-`. Потоки должны быть виртуальными и называться `worker-0` и `worker-1`. Первый поток должен быть в состоянии `NEW`.
- `Lesson02ExecutorExerciseTest` проверяет `ExecutorVirtualThreadRunner`. Для пяти задач метод должен вернуть пять значений `true`. Для нуля задач метод должен вернуть пустой список.

Пока заготовки не написаны, тесты падают. Это нормально.

Запуск всех тестов задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson02.*ExerciseTest"
```

Запуск одного теста задания.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson02.Lesson02ExerciseTest"
```

В IntelliJ IDEA откройте нужный класс теста и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.

<a id="lesson02-zadanie-podskazka"></a>
### Подсказка

Нужные приёмы показаны в теории этого урока. Смотрите разделы «Имя потока», «Короткий способ», «**factory**» и «Один поток на задачу в **executor**».

Результат задачи из **executor** приходит через `Future`. Раздел «`close` ждёт все задачи» показывает, как закрыть **executor**.

[↑ К оглавлению](#toc)
