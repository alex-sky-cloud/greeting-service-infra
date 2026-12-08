# Урок 2. Способы создать **virtual thread**

После урока вы сможете создать **virtual thread** тремя способами и запустить пачку задач через **executor**. Вы научитесь давать потокам имена.

## Теория

### **builder** и метод `start`

Основной способ это **builder** `Thread.ofVirtual()`. Метод `start` создаёт поток и сразу запускает его.

```java
AtomicBoolean executed = new AtomicBoolean();
Thread thread = Thread.ofVirtual().start(() -> executed.set(true));
thread.join();

assertThat(executed).isTrue();
assertThat(thread.isVirtual()).isTrue();
```

### Метод `unstarted`

Метод `unstarted` создаёт поток без запуска. Такой поток ждёт вызова `start()` и находится в состоянии `NEW`.

```java
Thread thread = Thread.ofVirtual().unstarted(() -> executed.set(true));

assertThat(thread.getState()).isEqualTo(Thread.State.NEW);
assertThat(executed).isFalse();

thread.start();
thread.join();
```

### Имя потока

**builder** умеет задавать имя. Имя помогает читать логи и **thread dump**.

```java
Thread thread = Thread.ofVirtual().name("report-worker").start(() -> { });
thread.join();

assertThat(thread.getName()).isEqualTo("report-worker");
```

### Короткий способ

Для простых случаев есть короткий способ. Метод `Thread.startVirtualThread` создаёт и запускает **virtual thread** без **builder**.

```java
Thread thread = Thread.startVirtualThread(() -> executed.set(true));
thread.join();

assertThat(thread.isVirtual()).isTrue();
```

### **factory**

Когда нужно много потоков с одинаковыми настройками, **builder** превращают в **factory**. Метод `name` с двумя параметрами добавляет к имени счётчик.

- Первый параметр это начало имени.
- Второй параметр это первый номер.

```java
ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

Thread first = factory.newThread(() -> { });
Thread second = factory.newThread(() -> { });

assertThat(first.getName()).isEqualTo("worker-0");
assertThat(second.getName()).isEqualTo("worker-1");
assertThat(first.getState()).isEqualTo(Thread.State.NEW);
```

**factory** только создаёт потоки. Запускать их нужно самому, поэтому состояние первого потока осталось `NEW`.

### Один поток на задачу в **executor**

Третий способ это **executor**, который запускает новый **virtual thread** на каждую задачу. Его создаёт `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача получает свой собственный поток.

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int index = 0; index < 5; index++) {
        futures.add(executor.submit(() -> Thread.currentThread().threadId()));
    }
}
```

![Три способа создать virtual thread, все ведут к новому virtual thread](images/lesson02-three-ways.png)

*Все три способа создают новый **virtual thread**.*

Идентификаторы потоков у разных задач разные.

```java
assertThat(threadIds).doesNotHaveDuplicates().hasSize(5);
```

![Executor запускает новый virtual thread на каждую задачу, идентификаторы разные](images/lesson02-one-thread-per-task.png)

*Каждая задача получает свой собственный **virtual thread**.*

### `close` ждёт все задачи

**executor** нужно закрывать, а удобнее всего писать `try` с ресурсами. Метод `close()` ждёт, пока завершатся все задачи.

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    executor.submit(() -> {
        Thread.sleep(300);
        finished.set(true);
        return null;
    });
}

// close() вернулся только после завершения задачи
assertThat(finished).isTrue();
```

![Метод close ждёт, пока завершатся все задачи executor](images/lesson02-close-waits.png)

*Метод `close` ждёт, пока завершатся все задачи **executor**.*

### Имена в **executor**

Если нужны имена потоков в **executor**, передайте ему **factory** через `Executors.newThreadPerTaskExecutor`.

```java
ThreadFactory factory = Thread.ofVirtual().name("news-", 0).factory();
try (ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)) {
    String name = executor.submit(() -> Thread.currentThread().getName()).get();

    assertThat(name).isEqualTo("news-0");
}
```

Так сделан проект loom-aggregator. В классе `StructuredReportService` стоят **factory** с префиксами `report-` и `news-`, и поэтому в логах видны понятные имена.

## Выводы

- Основной способ создать **virtual thread** это **builder** `Thread.ofVirtual()`.
- Метод `Thread.startVirtualThread` делает то же самое без **builder**.
- `Executors.newVirtualThreadPerTaskExecutor()` запускает новый **virtual thread** на каждую задачу.
- **factory** задаёт общие настройки, например имена со счётчиком, но сама потоки не запускает.
- Метод `close()` у **executor** ждёт завершения всех задач.

## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Javadoc класса Thread](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html)
- [Javadoc класса Executors](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Executors.html)
- [Руководство Oracle по virtual threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

## Пример в тестах

Примеры лежат в классе `Lesson02ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson02/examples/Lesson02ExamplesTest.java`.

Тесты идут в порядке теории. Это `builderCreatesAndStartsThread`, `unstartedThreadWaitsForStart`, `builderSetsName`, `shortcutStartsVirtualThread`, `factoryNumbersThreads`, `executorStartsNewVirtualThreadForEveryTask`, `executorCloseWaitsForTasks` и `executorWithFactoryUsesItsNames`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson02.examples.Lesson02ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

## Задание

Нужно написать класс `VirtualThreadCreation`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson02/VirtualThreadCreation.java`.

Метод `startNamed` создаёт и запускает **virtual thread** с заданным именем через `Thread.ofVirtual()`. Он возвращает запущенный поток.

Метод `startWithShortcut` запускает **virtual thread** методом `Thread.startVirtualThread` и возвращает его.

Метод `numberedFactory` возвращает **factory** для **virtual threads**. Потоки получают имена из переданного начала и номера с нуля. **factory** не запускает потоки.

Метод `runInExecutor` запускает заданное число задач через `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача возвращает `Thread.currentThread().isVirtual()`. Метод возвращает список этих ответов в порядке запуска задач.

Тест задания называется `Lesson02ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson02/Lesson02ExerciseTest.java`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson02.Lesson02ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson02ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.
