# Урок 2. Способы создать виртуальный поток

После урока вы сможете создать виртуальный поток тремя способами и запустить пачку задач через executor. Вы научитесь давать потокам имена.

## Теория

Основной способ это строитель `Thread.ofVirtual()`. Метод `start` создаёт поток и сразу запускает его.

```java
AtomicBoolean executed = new AtomicBoolean();
Thread thread = Thread.ofVirtual().start(() -> executed.set(true));
thread.join();

assertThat(executed).isTrue();
assertThat(thread.isVirtual()).isTrue();
```

Метод `unstarted` создаёт поток без запуска. Такой поток ждёт вызова `start()` и находится в состоянии `NEW`.

```java
Thread thread = Thread.ofVirtual().unstarted(() -> executed.set(true));

assertThat(thread.getState()).isEqualTo(Thread.State.NEW);
assertThat(executed).isFalse();

thread.start();
thread.join();
```

Строитель умеет задавать имя. Имя помогает читать логи и дампы потоков.

```java
Thread thread = Thread.ofVirtual().name("report-worker").start(() -> { });
thread.join();

assertThat(thread.getName()).isEqualTo("report-worker");
```

Для простых случаев есть короткий способ. Метод `Thread.startVirtualThread` создаёт и запускает виртуальный поток без строителя.

```java
Thread thread = Thread.startVirtualThread(() -> executed.set(true));
thread.join();

assertThat(thread.isVirtual()).isTrue();
```

Когда нужно много потоков с одинаковыми настройками, строитель превращают в фабрику. Метод `name` с двумя параметрами добавляет к имени счётчик. Первый параметр это начало имени. Второй параметр это первый номер.

```java
ThreadFactory factory = Thread.ofVirtual().name("worker-", 0).factory();

Thread first = factory.newThread(() -> { });
Thread second = factory.newThread(() -> { });

assertThat(first.getName()).isEqualTo("worker-0");
assertThat(second.getName()).isEqualTo("worker-1");
assertThat(first.getState()).isEqualTo(Thread.State.NEW);
```

Фабрика только создаёт потоки. Запускать их нужно самому, поэтому состояние первого потока осталось `NEW`.

Третий способ это executor, который запускает новый виртуальный поток на каждую задачу. Его создаёт `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача получает свой собственный поток.

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int index = 0; index < 5; index++) {
        futures.add(executor.submit(() -> Thread.currentThread().threadId()));
    }
}
```

![Три способа создать виртуальный поток, все ведут к новому виртуальному потоку](images/lesson02-three-ways.png)

*Все три способа создают новый виртуальный поток.*


Идентификаторы потоков у разных задач разные.

```java
assertThat(threadIds).doesNotHaveDuplicates().hasSize(5);
```

![Executor запускает новый виртуальный поток на каждую задачу, идентификаторы разные](images/lesson02-one-thread-per-task.png)

*Каждая задача получает свой собственный виртуальный поток.*


Executor нужно закрывать, а удобнее всего писать `try` с ресурсами. Метод `close()` ждёт, пока завершатся все задачи.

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

*Метод close ждёт, пока завершатся все задачи executor.*


Если нужны имена потоков в executor, передайте ему фабрику через `Executors.newThreadPerTaskExecutor`.

```java
ThreadFactory factory = Thread.ofVirtual().name("news-", 0).factory();
try (ExecutorService executor = Executors.newThreadPerTaskExecutor(factory)) {
    String name = executor.submit(() -> Thread.currentThread().getName()).get();

    assertThat(name).isEqualTo("news-0");
}
```

Так сделан проект loom-aggregator. В классе `StructuredReportService` стоят фабрики `report-` и `news-`, и поэтому в логах видны понятные имена.

## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Javadoc класса Thread](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html)
- [Javadoc класса Executors](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Executors.html)
- [Руководство Oracle по виртуальным потокам](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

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

Метод `startNamed` создаёт и запускает виртуальный поток с заданным именем через `Thread.ofVirtual()`. Он возвращает запущенный поток.

Метод `startWithShortcut` запускает виртуальный поток методом `Thread.startVirtualThread` и возвращает его.

Метод `numberedFactory` возвращает фабрику виртуальных потоков. Потоки получают имена из переданного начала и номера с нуля. Фабрика не запускает потоки.

Метод `runInExecutor` запускает заданное число задач через `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача возвращает `Thread.currentThread().isVirtual()`. Метод возвращает список этих ответов в порядке запуска задач.

Тест задания называется `Lesson02ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson02/Lesson02ExerciseTest.java`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson02.Lesson02ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson02ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.
