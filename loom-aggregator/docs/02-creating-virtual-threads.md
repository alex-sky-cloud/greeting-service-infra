# Урок 2. Способы создать **virtual thread**

После урока вы сможете создать **virtual thread** тремя способами и запустить группу задач через **executor**. Вы также научитесь давать потокам имена.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson02-teoriya)
  - [Thread.Builder и метод start](#lesson02-builder-i-metod-start)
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
### **Thread.Builder** и метод `start`

Основной способ создать **virtual thread** это использовать **Thread.Builder**.

- **Thread.Builder** это интерфейс, вложенный в класс `java.lang.Thread`. Он появился в Java 21.
- Он описывает объект, который сначала настраивает будущий поток, а потом создаёт его.
- У него два вложенных интерфейса: `Thread.Builder.OfVirtual` для **virtual thread** и `Thread.Builder.OfPlatform` для **platform thread**.

Получить **builder** для **virtual thread** можно статическим методом `Thread.ofVirtual()`. 

```java

Thread.Builder builder = Thread.ofVirtual();
```

Метод объявлен в классе `java.lang.Thread` и возвращает объект типа `Thread.Builder.OfVirtual`. 
 - Внутри он создаёт объект класса `ThreadBuilders.VirtualThreadBuilder`. 

```java

  public static Builder.OfVirtual ofVirtual() {
        return new ThreadBuilders.VirtualThreadBuilder();
    }
```

 - Этот класс лежит в пакете `java.lang`, в файле `ThreadBuilders.java`, и снаружи пакета он не виден.

Метод `start(Runnable task)` объявлен в интерфейсе **Thread.Builder**. 
- Javadoc описывает его так: «Creates a new Thread from the current state of the builder and schedules it to execute». 
- Метод создаёт поток с задачей `task` и сразу передаёт его планировщику на выполнение.

Реализация метода в классе `ThreadBuilders.VirtualThreadBuilder` состоит из двух шагов:

```java
public Thread start(Runnable task) {
    Thread thread = unstarted(task);
    thread.start();
    return thread;
}
```

- Сначала метод вызывает `unstarted(task)` и получает поток, который ещё **не запущен**.
- Затем он вызывает у этого потока `start()`.

Посмотреть реализацию метода можно в IntelliJ IDEA:
 - Поставь курсор на `start` в выражении `Thread.ofVirtual().start(...)` и нажми `Ctrl+Alt+B`. IDEA откроет класс `ThreadBuilders.VirtualThreadBuilder` из исходников JDK.

Пример создаёт **virtual thread** методом `start` и проверяет, что задача выполнилась.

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

![Thread.ofVirtual() возвращает builder, его start(task) вызывает unstarted(task) и затем thread.start(), virtual thread попадает в scheduler](images/lesson02-builder-start-chain.png)

*Метод `start(task)` у **builder** сначала создаёт **virtual thread** методом `unstarted(task)`, а потом запускает его вызовом `thread.start()`. Запущенный **virtual thread** попадает в **scheduler**, это `ForkJoinPool`.*

<a id="lesson02-metod-unstarted"></a>
### Метод `unstarted`

Метод `unstarted(Runnable task)` тоже объявлен в интерфейсе **Thread.Builder**. Javadoc описывает его так: «Creates a new Thread from the current state of the builder to run the given task. The Thread's start method must be invoked to schedule the thread to execute».

- Метод создаёт поток с задачей `task`, но не запускает его.
- Такой поток находится в состоянии **NEW**.
- Поток начнёт работу только после вызова `start()`.

Реализация лежит в том же классе `ThreadBuilders.VirtualThreadBuilder`. Метод вызывает `newVirtualThread(...)` и передаёт ей планировщик, имя потока и задачу. Метод `start()` при этом не вызывается.

Пример создаёт поток методом `unstarted` и показывает его состояние до запуска и после.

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

Итак, мы создали **virtual thread** двумя методами интерфейса **Thread.Builder**:
- `start` создаёт поток и сразу запускает его;
- `unstarted` создаёт поток, а запуск откладывает до вызова `start()`.

Оба метода реализованы в классе `ThreadBuilders.VirtualThreadBuilder`, и `start` внутри вызывает `unstarted`.

<a id="lesson02-imya-potoka"></a>
### Имя потока

У **virtual thread** по умолчанию `нет имени`. 
 - Метод `getName()` у такого потока возвращает пустую строку. Имя нужно, чтобы различать потоки в логах и **thread dump**.

Задать имя можно методом `name(String name)`. Метод объявлен в интерфейсе **Thread.Builder**. Javadoc описывает его так: «Sets the thread name». Метод возвращает тот же **builder**, поэтому вызовы можно писать цепочкой.

```java
name(String name)
```

- `name(String name)` задаёт одно и то же имя всем потокам, которые создаст этот **builder** и **отключает** `нумерацию` виртуальных потоков.
  - Номер к имени не дописывается.
  - Это удобно, когда **builder** создаёт один поток, однако ниже `показана` **проблема**, когда один `Builde`r используется для создания **нескольких** `виртуальных потоков`.
  
```java

public static void main(String[] args) throws InterruptedException {
  // один builder с именем без номера
  Thread.Builder builder = Thread.ofVirtual().name("report-worker");

  Thread[] threads = new Thread[3];

  // три virtual thread из одного builder, у каждого свой «сервис»
  for (int service = 1; service <= 3; service++) {
    int serviceNumber = service;

    threads[service - 1] = builder.start(() -> {
      Thread current = Thread.currentThread();
      System.out.println("поток " + current.getName() + " id=" + current.threadId() + " вызывает сервис " + serviceNumber);

      // имитация вызова внешнего сервиса
      try {
        Thread.sleep(3000 + serviceNumber * 100);
      } catch (InterruptedException e) {
        System.out.println(e.getCause().toString());
      }

      System.out.println("поток " + current.getName() + " id=" + current.threadId() + " получил ответ сервиса " + serviceNumber);
    });
  }

  // ждём все три потока
  for (Thread thread : threads) {
    thread.join();
  }
}
```

```shell

поток report-worker id=26 вызывает сервис 1
поток report-worker id=29 вызывает сервис 3
поток report-worker id=28 вызывает сервис 2
поток report-worker id=26 получил ответ сервиса 1
поток report-worker id=28 получил ответ сервиса 2
поток report-worker id=29 получил ответ сервиса 3
```

```java
name(String prefix, long start)
```

- `name(String prefix, long start)` включает нумерацию.
  - К префиксу дописывается номер. Первый номер равен `start`.
  - После создания каждого виртуального потока, номер растёт на единицу.
  - Например, `name("worker-", 0)` даёт имена `worker-0`, `worker-1`, `worker-2`.
  - Нумерацию используют, когда один **builder** или **ThreadFactory** создаёт много потоков и их нужно различать.
- Метод `unstarted` берёт заданное имя и передаёт его новому потоку.

```java

 public static void main(String[] args) throws InterruptedException {
        // пример 1: нумерация через name(prefix, start)
        Thread.Builder builder = Thread.ofVirtual().name("worker-", 0);

        Thread[] threads = new Thread[3];

        // три virtual thread получают worker-0, worker-1, worker-2
        for (int service = 1; service <= 3; service++) {
            int serviceNumber = service;

            threads[service - 1] = builder.start(() -> {
                try {
                    Thread.sleep(serviceNumber * 100);
                } catch (InterruptedException e) {
                    System.out.println(e.getMessage());
                }

                System.out.println(Thread.currentThread().getName() + " вызвал сервис " + serviceNumber);
            });
        }

        // ждём все три потока
        for (Thread thread : threads) {
            thread.join();
        }

        // пример 2: unstarted берёт заданное имя и передаёт его новому потоку
        Thread reportThread = Thread.ofVirtual().name("report-worker").unstarted(() -> System.out.println("выполняется в " + Thread.currentThread().getName()));

        // поток создан, но ещё не запущен, имя у него уже есть
        System.out.println("имя: " + reportThread.getName() + ", состояние: " + reportThread.getState());

        reportThread.start();
        reportThread.join();
    }
```

```shell

worker-0 вызвал сервис 1
worker-1 вызвал сервис 2
worker-2 вызвал сервис 3
имя: report-worker, состояние: NEW
выполняется в report-worker
```

Посмотреть объявление можно в IntelliJ IDEA. Поставь курсор на `name` в выражении `Thread.ofVirtual().name(...)` и нажми `Ctrl+B`. IDEA откроет интерфейс **Thread.Builder** в файле `Thread.java`. Чтобы открыть реализацию, нажми `Ctrl+Alt+B`.

Пример создаёт **virtual thread** с именем `report-worker` и печатает это имя.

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

Итак, мы дали потоку имя методом `name` интерфейса **Thread.Builder**. Имя сохраняет класс `ThreadBuilders.BaseThreadBuilder`, а метод `start` передаёт его новому потоку.

<a id="lesson02-korotkiy-sposob"></a>
### Короткий способ

Для простых случаев **builder** не нужен. Создать и запустить **virtual thread** можно одним вызовом статического метода `Thread.startVirtualThread(Runnable task)`.

- Метод объявлен в классе `java.lang.Thread`. Он появился в Java 21.
- Javadoc описывает его так: «Creates a virtual thread to execute a task and schedules it to execute».
- Javadoc также говорит, что вызов равен выражению `Thread.ofVirtual().start(task)`.

Реализация лежит в том же классе `Thread`:

```java
public static Thread startVirtualThread(Runnable task) {
    Objects.requireNonNull(task);
    var thread = ThreadBuilders.newVirtualThread(null, null, 0, task);
    thread.start();
    return thread;
}
```

- Метод проверяет, что задача не равна `null`.
- Затем он создаёт **virtual thread** через `ThreadBuilders.newVirtualThread`. Имя при этом не задаётся.
- После этого метод запускает поток и возвращает его.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `startVirtualThread` и нажми `Ctrl+B`. IDEA откроет класс `Thread` из исходников JDK.

Пример запускает **virtual thread** коротким способом и проверяет, что поток виртуальный.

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

Итак, мы запустили **virtual thread** методом `Thread.startVirtualThread` из класса `java.lang.Thread`. Метод делает то же, что `Thread.ofVirtual().start(task)`, но не позволяет задать имя и другие настройки.

<a id="lesson02-factory"></a>
### **factory**

Иногда нужно много потоков с одинаковыми настройками. Тогда настройки задают в **builder** один раз, а потоки создаёт **factory**.

**factory** это объект типа `java.util.concurrent.ThreadFactory`. Это интерфейс с одним методом `newThread(Runnable r)`. Javadoc описывает этот метод так: «Constructs a new unstarted Thread to run the given runnable». Значит, **factory** только создаёт поток и не запускает его.

Получить **factory** можно методом `factory()` интерфейса **Thread.Builder**. Javadoc описывает его так: «Returns a ThreadFactory to create threads from the current state of the builder. The returned thread factory is safe for use by multiple concurrent threads».

- Для **virtual threads** метод возвращает объект класса `ThreadBuilders.VirtualThreadFactory`.
- Метод `newThread` этого класса вызывает `newVirtualThread(...)` и не вызывает `start()`.

Имена со счётчиком задаёт метод `name(String prefix, long start)` интерфейса **Thread.Builder**. Javadoc описывает его так: «Sets the thread name to be the concatenation of a string prefix and the string representation of a counter value».

- Первый параметр это начало имени.
- Второй параметр это первый номер.
- После создания каждого потока счётчик увеличивается на единицу.

**factory** получает копию счётчика в момент вызова `factory()`. Каждый вызов `newThread` берёт следующий номер. Это видно в методе `nextThreadName()` класса `ThreadBuilders.BaseThreadFactory`.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `factory` в выражении `Thread.ofVirtual().name("worker-", 0).factory()` и нажми `Ctrl+Alt+B`. IDEA откроет класс `ThreadBuilders.VirtualThreadBuilder`.

Пример создаёт **factory** с префиксом `worker-` и получает из неё два потока.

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

**factory** только создаёт потоки. Запускать их нужно самому, поэтому оба потока остались в состоянии **NEW**.

Итак, мы получили **factory** методом `factory()` интерфейса **Thread.Builder**, а имена со счётчиком задали методом `name(String prefix, long start)`. Потоки создаёт метод `newThread` класса `ThreadBuilders.VirtualThreadFactory`, и он их не запускает.

![ThreadFactory из Thread.ofVirtual().name("worker-", 0).factory() выдаёт virtual threads с именами worker-0, worker-1, worker-2](images/lesson02-factory-names.png)

*Каждый вызов `newThread(task)` берёт следующий номер, поэтому **virtual threads** получают имена `worker-0`, `worker-1`, `worker-2`. **factory** создаёт потоки в состоянии `NEW` и не запускает их.*

<a id="lesson02-odin-potok-na-zadachu-v-executor"></a>
### Один поток на задачу в **executor**

Третий способ подходит для группы задач. Это **executor**, который запускает новый **virtual thread** на каждую задачу.

**executor** создаёт статический метод `Executors.newVirtualThreadPerTaskExecutor()`. Метод объявлен в классе `java.util.concurrent.Executors` и появился в Java 21. Javadoc описывает его так: «Creates an Executor that starts a new virtual Thread for each task. The number of threads created by the Executor is unbounded».

Реализация метода короткая:

```java
public static ExecutorService newVirtualThreadPerTaskExecutor() {
    ThreadFactory factory = Thread.ofVirtual().factory();
    return newThreadPerTaskExecutor(factory);
}
```

- Метод создаёт **factory** для **virtual threads** через `Thread.ofVirtual().factory()`.
- Затем он передаёт эту **factory** методу `newThreadPerTaskExecutor`.
- Этот метод возвращает объект класса `ThreadPerTaskExecutor` из пакета `java.util.concurrent`.

Задачу в **executor** передают методом `submit`. Класс `ThreadPerTaskExecutor` на каждый вызов `submit` создаёт новый поток через **factory** и запускает его. Поэтому каждая задача получает свой собственный поток.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `newVirtualThreadPerTaskExecutor` и нажми `Ctrl+B`. IDEA откроет класс `Executors` из исходников JDK.

Пример запускает пять задач. Каждая задача возвращает идентификатор своего потока.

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

Идентификаторы потоков у разных задач разные. Значит, каждая задача выполнилась в своём потоке.

![Executor запускает новый virtual thread на каждую задачу, идентификаторы разные](images/lesson02-one-thread-per-task.png)

*Каждая задача получает свой собственный **virtual thread**.*

Итак, мы запустили группу задач через `Executors.newVirtualThreadPerTaskExecutor()`. Метод лежит в классе `java.util.concurrent.Executors`. Внутри он берёт **factory** из `Thread.ofVirtual().factory()` и создаёт `ThreadPerTaskExecutor`.

<a id="lesson02-close-zhdet-vse-zadachi"></a>
### `close` ждёт все задачи

**executor** нужно закрывать после работы. Удобнее всего писать `try` с ресурсами, потому что тогда **executor** закрывается сам.

Это возможно, потому что интерфейс `java.util.concurrent.ExecutorService` наследует `AutoCloseable`. Метод `close()` появился в нём в Java 19. Javadoc описывает его так: «Initiates an orderly shutdown in which previously submitted tasks are executed, but no new tasks will be accepted. This method waits until all tasks have completed execution and the executor has terminated».

- Метод запрещает принимать новые задачи.
- Затем он ждёт, пока завершатся все уже принятые задачи.
- В классе `ThreadPerTaskExecutor` метод `close()` вызывает закрытый метод `awaitTermination()`, который ждёт завершения всех потоков **executor**.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `ExecutorService` и нажми `Ctrl+B`, затем найди метод `close()`. Реализацию для **virtual threads** открывает `Ctrl+Alt+B` на методе `close()`, если выбрать класс `ThreadPerTaskExecutor`.

Пример запускает задачу, которая спит триста миллисекунд, и проверяет флаг после выхода из `try`.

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

Итак, мы закрыли **executor** через `try` с ресурсами. Метод `close()` объявлен в интерфейсе `ExecutorService` и ждёт завершения всех задач.

<a id="lesson02-imena-v-executor"></a>
### Имена в **executor**

Метод `Executors.newVirtualThreadPerTaskExecutor()` создаёт потоки без имени. Иногда в логах нужны понятные имена потоков. Тогда **factory** с именами передают в **executor** самостоятельно.

Для этого есть статический метод `Executors.newThreadPerTaskExecutor(ThreadFactory threadFactory)`. Метод объявлен в классе `java.util.concurrent.Executors` и появился в Java 21. Javadoc описывает его так: «Creates an Executor that starts a new Thread for each task. The number of threads created by the Executor is unbounded».

- Метод принимает любую **factory**.
- Если передать **factory** из `Thread.ofVirtual().name("news-", 0).factory()`, то **executor** будет создавать **virtual threads** с именами `news-0`, `news-1` и так далее.

Пример создаёт **executor** с такой **factory** и печатает имя потока задачи.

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

Итак, мы задали имена потоков в **executor**. **factory** мы получили методом `factory()` интерфейса **Thread.Builder**, а **executor** создали методом `Executors.newThreadPerTaskExecutor`.

Так сделан проект loom-aggregator. В классе `StructuredReportService` стоят **factory** с префиксами `report-` и `news-`. Поэтому в логах видны понятные имена потоков.

[↑ К оглавлению](#toc)

<a id="lesson02-vyvody"></a>
## Выводы

- Основной способ создать **virtual thread** это **Thread.Builder**, который возвращает метод `Thread.ofVirtual()`.
- Метод `start` создаёт и запускает поток. Метод `unstarted` только создаёт поток в состоянии **NEW**.
- Метод `Thread.startVirtualThread` делает то же, что `Thread.ofVirtual().start(task)`, но без настроек.
- **factory** типа `ThreadFactory` задаёт общие настройки, например имена со счётчиком. Сама **factory** потоки не запускает.
- `Executors.newVirtualThreadPerTaskExecutor()` запускает новый **virtual thread** на каждую задачу.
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

Примеры этого урока лежат в классе `Lesson02ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson02/examples/Lesson02ExamplesTest.java`.

Тесты идут в том же порядке, что и разделы теории. Это `builderCreatesAndStartsThread`, `unstartedThreadWaitsForStart`, `builderSetsName`, `shortcutStartsVirtualThread`, `factoryNumbersThreads`, `executorStartsNewVirtualThreadForEveryTask`, `executorCloseWaitsForTasks` и `executorWithFactoryUsesItsNames`.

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

Урок 2 показал три способа создать **virtual thread** и четвёртый способ запустить группу задач.

- Первый способ это **builder** `Thread.ofVirtual()`.
- Второй способ это короткий метод `Thread.startVirtualThread`.
- Третий способ это **factory** типа `ThreadFactory`, которая создаёт потоки по одному.
- Четвёртый способ это **executor** `Executors.newVirtualThreadPerTaskExecutor()`.

В задании на каждый способ есть свой маленький класс. В каждом классе один метод. Так вы попробуете все четыре способа своими руками.

<a id="lesson02-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать четыре класса. Все четыре класса лежат в папке `src/main/java/ru/interview/loom/lessons/lesson02/`. Пакет у всех классов `ru.interview.loom.lessons.lesson02`.

- Класс `VirtualThreadCreation`. Метод `public Thread startNamed(String name, Runnable task)` создаёт и запускает **virtual thread** через **builder** `Thread.ofVirtual()`. Поток получает имя `name` и выполняет `task`. Метод возвращает запущенный поток.
- Класс `ShortcutVirtualThreadStarter`. Метод `public Thread startWithShortcut(Runnable task)` запускает **virtual thread** методом `Thread.startVirtualThread`. Метод возвращает запущенный поток.
- Класс `VirtualThreadFactories`. Метод `public ThreadFactory numberedFactory(String prefix)` возвращает **factory** для **virtual threads**.
  - Первый поток получает имя из `prefix` и номера `0`.
  - Второй поток получает имя из `prefix` и номера `1`.
  - Для `prefix`, равного `worker-`, имена будут `worker-0` и `worker-1`.
  - **factory** не запускает потоки. Созданный поток остаётся в состоянии `NEW`. Это состояние значит, что поток создан, но ещё не запущен.
- Класс `ExecutorVirtualThreadRunner`. Метод `public List<Boolean> runInExecutor(int taskCount) throws InterruptedException, ExecutionException` запускает `taskCount` задач через `Executors.newVirtualThreadPerTaskExecutor()`.
  - Каждая задача возвращает `Thread.currentThread().isVirtual()`.
  - Метод возвращает список этих ответов в порядке запуска задач.
  - Для нуля задач список пустой.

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
