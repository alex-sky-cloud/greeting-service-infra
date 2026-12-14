# Урок 2. Способы создать **virtual thread**

После урока вы сможете создать **virtual thread** тремя способами и запустить группу задач через **ExecutorService**. Вы также научитесь давать потокам имена.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson02-teoriya)
  - [**Thread.Builder** и метод `start`](#lesson02-builder-i-metod-start)
  - [Метод `unstarted`](#lesson02-metod-unstarted)
  - [Имя потока](#lesson02-imya-potoka)
  - [Короткий способ](#lesson02-korotkiy-sposob)
  - [`factory` для нескольких виртуальных потоков](#lesson02-factory)
  - [ExecutorService для группы задач на virtual threads](#lesson02-odin-potok-na-zadachu-v-executorservice)
  - [`close` ждёт все задачи](#lesson02-close-zhdet-vse-zadachi)
  - [Как назначить имена `виртуальным потокам` при использовании `ExecutorService`](#lesson02-imena-v-executor)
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
  - Это удобно, когда **builder** создаёт один поток, однако ниже `показана` **проблема**, когда один `Builder` используется для создания **нескольких** `виртуальных потоков`.
  
```java

public static void main(String[] args) throws InterruptedException {
  // один builder с именем без номера
  Thread.Builder builder = Thread.ofVirtual().name("report-worker");

  // внешние сервисы, с которых собираем данные
  List<String> services = List.of("users", "orders", "payments");

  // для каждого сервиса стартуем свой virtual thread из одного builder
  List<Thread> threads = services.stream()
          .map(service -> builder.start(() -> {
            Thread current = Thread.currentThread();
            System.out.println("поток " + current.getName() + " id=" + current.threadId() + " вызывает сервис " + service);

            // имитация вызова внешнего сервиса
            try {
              Thread.sleep(3000);
            } catch (InterruptedException e) {
              System.out.println("поток " + current.getName() + " прерван");
              return;
            }

            System.out.println("поток " + current.getName() + " id=" + current.threadId() + " получил ответ сервиса " + service);
          }))
          .toList();

  // ждём все потоки
  for (Thread thread : threads) {
    thread.join();
  }
}
```

```shell

поток report-worker id=28 вызывает сервис orders
поток report-worker id=29 вызывает сервис payments
поток report-worker id=26 вызывает сервис users
поток report-worker id=28 получил ответ сервиса orders
поток report-worker id=26 получил ответ сервиса users
поток report-worker id=29 получил ответ сервиса payments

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

  // внешние сервисы, с которых собираем данные
  List<String> services = List.of("users", "orders", "payments");

  // для каждого сервиса стартуем свой virtual thread: worker-0, worker-1, worker-2
  List<Thread> threads = services.stream()
          .map(service -> builder.start(() -> {
            // имитация вызова внешнего сервиса
            try {
              Thread.sleep(100);
            } catch (InterruptedException e) {
              System.out.println(Thread.currentThread().getName() + " прерван");
              return;
            }

            System.out.println(Thread.currentThread().getName() + " вызвал сервис " + service);
          }))
          .toList();

  // ждём все потоки
  for (Thread thread : threads) {
    thread.join();
  }

  // пример 2: unstarted берёт заданное имя и передаёт его новому потоку
  Thread reportThread = Thread.ofVirtual()
          .name("report-worker")
          .unstarted(() -> System.out.println("выполняется в " + Thread.currentThread().getName()));

  // поток создан, но ещё не запущен, имя у него уже есть
  System.out.println("имя: " + reportThread.getName() + ", состояние: " + reportThread.getState());

  reportThread.start();
  reportThread.join();
}
```

```shell

worker-2 вызвал сервис payments
worker-0 вызвал сервис users
worker-1 вызвал сервис orders
имя: report-worker, состояние: NEW
выполняется в report-worker
```

Посмотреть объявление можно в IntelliJ IDEA. 
 - Поставь курсор на `name` в выражении `Thread.ofVirtual().name(...)` и нажми `Ctrl+B`. 
 - IDEA откроет интерфейс **Thread.Builder** в файле `Thread.java`. 
 - Чтобы открыть реализацию, нажми `Ctrl+Alt+B`.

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
### `factory` для нескольких виртуальных потоков

Иногда нужно много потоков с одинаковыми настройками. 
- Тогда настройки задают в **builder** один раз, а потоки создаёт **factory**.

**factory** это объект типа `java.util.concurrent.ThreadFactory`. 
  - Это интерфейс с одним методом `newThread(Runnable r)`. 
  - Javadoc описывает этот метод так: «Constructs a new unstarted Thread to run the given runnable». 
    - Каждый вызов `newThread` создаёт один новый поток и не запускает его.
- То есть, **factory** только создаёт потоки, а запускать их нужно отдельно.

Получить **factory** можно методом `factory()` интерфейса **Thread.Builder**. 
 - Javadoc описывает его так: «Returns a ThreadFactory to create threads from the current state of the builder. The returned thread factory is safe for use by multiple concurrent threads».
- (Возвращает `ThreadFactory` для создания потоков из текущего состояния `Thread.Builder`. Возвращенная `thread factory` безопасна для использования несколькими `одновременно работающими` потоками.)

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

```textmate

`join` здесь не нужен, потому что эти потоки вообще не запускались. 
- `factory.newThread(...)` только создаёт объект `Thread` в состоянии `NEW`, а `start()` никто не вызывал. Значит, никакой код в этих потоках не выполняется, и ждать нечего.
- Имя и состояние печатает сам **main thread**. Он просто читает поля созданных объектов `Thread`, а для этого потоку не нужно работать. 
- Поэтому `main` спокойно доходит до конца и печатает `NEW`.
```



**factory** только создаёт потоки. Запускать их нужно самому, поэтому оба потока остались в состоянии **NEW**.

Итак, мы получили **factory** методом `factory()` интерфейса **Thread.Builder**, а имена со счётчиком задали методом `name(String prefix, long start)`. Потоки создаёт метод `newThread` класса `ThreadBuilders.VirtualThreadFactory`, и он их не запускает.

![ThreadFactory из Thread.ofVirtual().name("worker-", 0).factory() выдаёт virtual threads с именами worker-0, worker-1, worker-2](images/lesson02-factory-names.png)

*Каждый вызов `newThread(task)` берёт следующий номер, поэтому **virtual threads** получают имена `worker-0`, `worker-1`, `worker-2`. **factory** создаёт потоки в состоянии `NEW` и не запускает их.*

<a id="lesson02-odin-potok-na-zadachu-v-executorservice"></a>
### ExecutorService для группы задач на virtual threads

Допустим, нужно собрать данные с нескольких внешних сервисов.
- Сервис `users` отдаёт пользователей.
- Сервис `orders` отдаёт заказы.
- Сервис `payments` отдаёт платежи.

Это группа задач. Каждая задача обращается к одному сервису и возвращает результат. Задачи не зависят друг от друга, поэтому их выгодно выполнять одновременно.

Можно создать для каждой задачи поток через **builder** или **factory**. Тогда запускать потоки, ждать их и собирать результаты придётся самому. 
- Чтобы не делать это самому, в Java есть готовый объект. Он называется **executor**.

### Что такое executor

**executor** - это объект, который принимает задачи и сам решает, в каком потоке их выполнить.

- Тип такого объекта описывает интерфейс `java.util.concurrent.Executor`. В нём один метод `execute(Runnable command)`.
- Javadoc интерфейса `Executor` начинается так: «An object that executes submitted Runnable tasks. This interface provides a way of decoupling task submission from the mechanics of how each task will be run, including details of thread use, scheduling, etc.»
  - **Перевод**: "`Executor` - это Объект, который выполняет переданные ему задачи **Runnable**. Этот интерфейс `отделяет передачу` задачи, от механики выполнения этой задачи, включая работу с потоками, планирование и так далее".

Javadoc метода `execute(Runnable command)` добавляет: «The command may execute in a new thread, in a pooled thread, or in the calling thread, at the discretion of the Executor implementation».
 - Перевод: " `execute(Runnable command)` - эта команда может выполниться в новом потоке, в потоке из пула или в вызывающем потоке, по усмотрению реализации Executor".

Для реализации наших целей, нам нужен более богатый интерфейс `java.util.concurrent.ExecutorService`. Он расширяет `Executor` и добавляет два важных свойства:
 - Метод `submit` возвращает объект `Future`. Через него можно дождаться результата задачи.
 - Метод `close()` ждёт завершения всех задач. Он появился в Java 19.

---

**ExecutorService** это не набор задач, а один объект, в который можно отдать много задач. 
- Каждый вызов `submit` передаёт ему одну задачу, и для неё создаётся свой **virtual thread**. 
- Слова «все задачи» означают все задачи, которые ты успел отдать этому **executor** через `submit`. 
- Метод `close()` останавливает **main thread** и держит его, пока все эти задачи не закончатся

```java

public static void main(String[] args) {
        // один executor, в который передаём три задачи
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

        // каждая задача выполняется в своём virtual thread
        for (String service : List.of("users", "orders", "payments")) {
            executor.submit(() -> {
                // имитация вызова внешнего сервиса
                Thread.sleep(500);

                System.out.println("задача " + service + " завершена");
                return service;
            });
        }

        System.out.println("main thread: задачи отданы, вызываю close()");

        // main thread ждёт здесь, пока не завершатся все три задачи
        executor.close();

        System.out.println("main thread: close() вернул управление");
    }
```

```shell

main thread: задачи отданы, вызываю close()
задача payments завершена
задача orders завершена
задача users завершена
main thread: close() вернул управление
```

---



Javadoc метода `close()` в интерфейсе `ExecutorService` говорит: «This method waits until all tasks have completed execution and the executor has terminated».
   - Перевод: "`close()` - Этот метод ждёт, пока все задачи завершат выполнение и `executor` остановится".
- Интерфейс `ExecutorService` расширяет `AutoCloseable`. Поэтому его можно открыть в блоке `try-with-resources`.

#### Чем `executor` отличается от `factory`

В предыдущем разделе мы получили **factory** методом `Thread.Builder.factory()`. 

Сравним её с **executor**:

- **factory** только создаёт `виртуальный поток`. Поток остаётся в состоянии `NEW`.
  - Запустить поток через `start()` нужно самому.
  - Дождаться потока через `join()` нужно самому.
  - Собрать результат из потока нужно самому.
  
- **executor** сам создаёт поток, и для этого внутри использует **factory**.
  - **executor** сам запускает `виртуальный поток`.
  - **executor** отдаёт результат через `Future`.
  - Метод `close()` у **executor** сам ждёт завершения задач.

---
"**executor** сам запускает **virtual thread**" значит одно: 
 - **executor** вызывает у потока `start()` вместо тебя. 
 - Это тот же `start()`, который ты вызываешь вручную после **factory**. Монтированием **executor** не занимается.

- Дальше всё идёт так же, как при ручном запуске. 
  - `start()` передаёт **virtual thread** планировщику, то есть `ForkJoinPool`. 
  - Планировщик монтирует его на свободный **carrier thread**. 
  - **executor** не знает про **carrier threads** и не выбирает их. Его работа заканчивается на вызове `start()`, а потом он ждёт результат.

---

Таким образом:
 - **factory** отвечает за создание потока. 
 - **executor** отвечает за весь путь задачи, от создания `виртуальный потока` до результата.


- Ниже пример, похожий на бизнес-код. 
  - Он собирает отчёт о пользователе из трёх внешних сервисов: `users`, `orders` и `payments`. 
  - Вызовы идут через обычный блокирующий `HttpClient` или `Webclient` из JDK, и каждый вызов работает в своём **virtual thread**.

```java

public static void main(String[] args) throws Exception {
  // итоговый отчёт, в который агрегируем ответы трёх сервисов
  record UserReport(String user, String orders, String payments) { }

  // WebClient из spring-webflux, общий для всех вызовов
  WebClient client = WebClient.create("http://localhost:8089");

  // executor создаёт отдельный virtual thread для каждого вызова сервиса
  try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

    // три запроса стартуют одновременно, каждый в своём virtual thread
    Future<String> user = executor.submit(() -> client.get().uri("/users/42").retrieve().bodyToMono(String.class).block());
    Future<String> orders = executor.submit(() -> client.get().uri("/orders?userId=42").retrieve().bodyToMono(String.class).block());
    Future<String> payments = executor.submit(() -> client.get().uri("/payments?userId=42").retrieve().bodyToMono(String.class).block());

    // get ждёт каждый ответ, и ответы собираются в один отчёт
    UserReport report = new UserReport(user.get(), orders.get(), payments.get());

    System.out.println(report);
  }
}
```

Обратите внимание на пример. 
 - Здесь мы явно не вызываем метод `close()`, потому что используется **try-with-resources**.

```java
// executor объявлен как ресурс в скобках try
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

    // задачи отправляются в executor
    Future<String> user = executor.submit(() -> client.get().uri("/users/42").retrieve().bodyToMono(String.class).block());

    // ...
}
```

- Строка `try (ExecutorService executor = ...)` автоматически вызовет метод `close()` в конце блока `try`.

Почему так происходит:

- **try-with-resources** работает с любым объектом, который реализует интерфейс **AutoCloseable**.
- Объект, объявленный в скобках `try`, называется **resource**.
- Когда блок `try` завершается, Java сама вызывает у **resource** метод `close()`. Это происходит и при обычном завершении блока, и при исключении.
- Начиная с Java 19, **ExecutorService** расширяет **AutoCloseable**:

```java
public interface ExecutorService extends Executor, AutoCloseable
```

- Поэтому **ExecutorService** можно объявить в скобках `try`.
- В конце блока Java вызывает `executor.close()`.
- `close()` ждёт, пока завершатся все задачи, отправленные через `submit`, и только потом закрывает **executor**.

Итак, мы не пишем `close()` вручную, используя **try-with-resources**. Java вызывает его сама, потому что **ExecutorService** реализует **AutoCloseable**.

---

Почему результат имеет тип `String`:

- Тип результата задаёт метод `bodyToMono(...)`, а не `uri(...)`.
- В примере вызван `bodyToMono(String.class)`.
- Поэтому **WebClient** возвращает тело ответа как сырой JSON-текст.
- Это сделано только для того, чтобы пример был короче.

Чтобы работать с DTO, передайте в `bodyToMono` класс **DTO**. 
 - Тогда тип `Future` тоже станет DTO:

```java
// ответ сервиса сразу превращается в объект UserDto
Future<UserDto> user = executor.submit(() -> client.get().uri("/users/42").retrieve().bodyToMono(UserDto.class).block());
```

- JSON в объект `UserDto` превращает библиотека **Jackson**.
- Поэтому **Jackson** должен быть в зависимостях проекта.
- В Spring Boot он подключается автоматически.

Итак, мы получаем DTO вместо строки, используя `bodyToMono(UserDto.class)`.

---



![factory и executor](images/lesson02-factory-vs-executor.png)

*Слева **factory** только создаёт **virtual threads**, а запускает их и ждёт **main thread**. Справа **executor** сам создаёт, запускает и ждёт **virtual threads** и отдаёт результаты через `Future`.*

### Что значит «один поток на задачу»

До появления **virtual threads**,  **executor** (`ExecutorService`) обычно был **thread pool** из **platform threads**.
- **Platform threads** дорогие, поэтому их создавали мало, и они по очереди выполняли все задачи.

- Например, `Executors.newFixedThreadPool(int nThreads)` создаёт ровно `nThreads` **platform threads**.
- Если все потоки заняты, новая задача ждёт в очереди. Javadoc говорит: «If additional tasks are submitted when all threads are active, they will wait in the queue until a thread is available».
  - Перевод: «Если передать дополнительные задачи, когда все потоки заняты, они будут ждать в очереди, пока не освободится поток».

Когда **ExecutorService** работает с **virtual threads**, такой пул **platform threads** в **executor** `не нужен`. 

 - Этот пул для `platform thread` существовал, чтобы экономить дорогие потоки. 
   - **Virtual thread** дешёвый, поэтому его создают на каждую задачу и не переиспользуют. 
   - Очереди задач на уровне **executor** нет. 
 - Это и значит `один поток на задачу`.

У **virtual threads** есть свой `пул потоков`, который создаёт JVM. 
- Это **scheduler** (`ForkJoinPool`) с набором **carrier threads**.
- **Carrier threads** это **platform threads**, на которых выполняются **virtual threads**.


Связь между **executor** и **scheduler** такая:

1. Задачу передают в **executor** методом `submit`.
2. **Executor** создаёт для неё новый **virtual thread** и запускает его методом `start`.
3. Запущенный **virtual thread** попадает в очередь **scheduler** для `virtual threads`.
4. **Scheduler** для `virtual threads`,  монтирует (**mount**) `virtual thread` на свободный **carrier thread**, и задача выполняется.
5. Если **virtual thread** блокируется, **scheduler** размонтирует (**unmount**) его и отдаёт **carrier thread** другому **virtual thread**.

**Executor** только создаёт и запускает **virtual threads**. 
 - А `виртуальным потоком` управляет **scheduler** для `virtual threads`, поэтому пул **carrier threads** в **executor** настраивать не нужно.

Правило «один поток на задачу» не главное.

Главная польза в другом:

- **executor** берёт на себя создание, запуск и ожидание потоков и отдаёт результаты через `Future`;
  - код, который уже написан на **ExecutorService**, переходит на **virtual threads** через замену одной строки.

```java
// было: пул из трёх platform threads, лишние задачи ждут в очереди
ExecutorService executor = Executors.newFixedThreadPool(3);

// стало: каждая задача сразу получает свой новый virtual thread
ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
```

### Метод `newVirtualThreadPerTaskExecutor()`

Метод `newVirtualThreadPerTaskExecutor()` создаёт такой **executor**. Он объявлен в классе `java.util.concurrent.Executors` как публичный статический метод. Он появился в Java 21.
 - Javadoc метода `newVirtualThreadPerTaskExecutor()` говорит: «Creates an Executor that starts a new virtual Thread for each task. The number of threads created by the Executor is unbounded».
    - Перевод: "Создаёт `Executor`, который запускает новый `virtual Thread` для каждой задачи. `Число потоков`, которые создаёт `Executor`, **не ограничено**".

Реализация метода `newVirtualThreadPerTaskExecutor()` в JDK 27 состоит из двух строк. 

```java

// публичный статический метод, возвращает ExecutorService
public static ExecutorService newVirtualThreadPerTaskExecutor() {
   
    // создаём factory, которая делает virtual threads
    ThreadFactory factory = Thread.ofVirtual().factory();
    
    // передаём эту factory в другой метод того же класса Executors
    return newThreadPerTaskExecutor(factory);
}
```

- Метод `Thread.ofVirtual().factory()` уже знаком из предыдущего раздела. Он возвращает **factory** для **virtual threads**.
- Метод `newThreadPerTaskExecutor(ThreadFactory)` объявлен в том же классе `Executors`.
- Возвращаемый тип `ExecutorService` описан выше. Это интерфейс с методами `submit` и `close()`.

### Метод `newThreadPerTaskExecutor(ThreadFactory)`, с аргументом `ThreadFactory`

Метод `newThreadPerTaskExecutor(ThreadFactory)` тоже публичный и статический. Он появился в Java 21. Его можно вызвать самому с любой **factory**. 
 - Например, с **factory** из **builder** с именами потоков.
 - Javadoc метода `newThreadPerTaskExecutor(ThreadFactory)` говорит: «Creates an Executor that starts a new Thread for each task. The number of threads created by the Executor is unbounded».
   - Перевод: "Создаёт `Executor`, который запускает новый `Thread` для каждой задачи. Число потоков, которые создаёт `Executor`, не ограничено».


```java

// публичный статический метод, принимает любую factory
public static ExecutorService newThreadPerTaskExecutor(ThreadFactory threadFactory) {
   
    // создаём объект класса ThreadPerTaskExecutor и возвращаем его как ExecutorService
    return ThreadPerTaskExecutor.create(threadFactory);
}
```

Класс `ThreadPerTaskExecutor` объявлен в пакете `java.util.concurrent`. Он package-private. Это значит, что из своего кода его не видно. С ним работают только через тип `ExecutorService`.
 - Javadoc класса `ThreadPerTaskExecutor` говорит: «An ExecutorService that starts a new thread for each task. The number of threads is unbounded».
  - Перевод: "`ExecutorService`, который запускает новый поток для каждой задачи. Число потоков не ограничено".

### Как метод `submit` запускает задачу

Теперь посмотрим, что происходит при вызове `submit`. Метод `submit(Callable<T> task)` в классе `ThreadPerTaskExecutor` выглядит так. 

```java

@Override
public <T> Future<T> submit(Callable<T> task) {
    
    // задача не должна быть null
    Objects.requireNonNull(task);
    
    // после shutdown новые задачи не принимаются
    ensureNotShutdown();
   
    // создаём Future, а внутри него новый поток через factory, но не запускаем
    var future = new ThreadBoundFuture<>(this, task);
    
    // берём этот поток из Future
    Thread thread = future.thread();
  
    // запускаем поток
    start(thread);
    
    // сразу возвращаем Future, не дожидаясь результата
    return future;
}
```

Поток создаётся в конструкторе `ThreadBoundFuture`.

```java

// создаём поток через factory и привязываем к нему задачу
this.thread = executor.newThread(this);
```

Метод `newThread(Runnable task)` обращается к **factory**.

```java

// factory создаёт новый поток в состоянии NEW
Thread thread = factory.newThread(task);
```

Метод `start(Thread thread)` запускает поток.

```java

// запускаем поток и привязываем его к executor
JLA.start(thread, this);
```

Итак, путь задачи такой.

- `submit` создаёт `ThreadBoundFuture` (статический класс).
- `ThreadBoundFuture` получает новый поток через `factory.newThread`.
- `submit` запускает этот поток методом `start`.

Для **virtual threads** `factory.newThread` создаёт новый **virtual thread**. Значит, каждая задача получает свой **virtual thread**.

Метод `close()` в `ThreadPerTaskExecutor` вызывает внутренний `awaitTermination()`. Он останавливает приём новых задач и ждёт, пока завершатся все запущенные потоки.

### Зачем это нужно

- Не нужно вручную создавать потоки.
- Не нужно вручную запускать потоки через `start()`.
- Не нужно вручную ждать потоки через `join()`.
- Результаты приходят через `Future`.
- Пула для `виртуальных потоков` (в ExecutorService) нет, поэтому задачи не ждут в очереди.
- `виртуальных потоков` столько, сколько задач. Это допустимо, потому что **virtual threads** дешёвые.
- Старый код на `ExecutorService` переходит на **virtual threads** заменой одной строки.

### Где посмотреть реализацию в IntelliJ IDEA

1. Поставь курсор на `newVirtualThreadPerTaskExecutor` и нажми `Ctrl+B`. IDEA откроет класс `Executors` из исходников JDK.
2. Поставь курсор на `newThreadPerTaskExecutor` в теле метода и снова нажми `Ctrl+B`.
3. Класс `ThreadPerTaskExecutor` откроется через `Ctrl+N`. Включи в окне поиска опцию поиска по классам вне проекта, потому что класс package-private.

### Пример

Пример собирает данные с трёх сервисов `users`, `orders` и `payments`. 
- Каждая задача ждёт полсекунды, как будто вызывает внешний сервис. Затем она возвращает строку с именем сервиса и данными потока. 
- По `isVirtual` видно, что задача выполнялась в **virtual thread**. 
- По `threadId` видно, что потоки разные. 
- Результаты печатает **main thread**.

```java
public static void main(String[] args) throws Exception {
   
    // три внешних сервиса, с которых собираем данные
    List<String> services = List.of("users", "orders", "payments");

    // executor создаёт отдельный virtual thread для каждой задачи, close() в конце блока ждёт все задачи
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

        // submit запускает задачу в новом virtual thread и сразу возвращает Future с будущим результатом
        List<Future<String>> futures = services.stream()
                .map(service -> executor.submit(() -> {
                    // имитация вызова внешнего сервиса
                    Thread.sleep(500);

                    Thread current = Thread.currentThread();
                    return service + ": virtual=" + current.isVirtual() + ", threadId=" + current.threadId();
                }))
                .toList();

        // get ждёт результат каждой задачи и выводит его
        for (Future<String> future : futures) {
            System.out.println(future.get());
        }
    }
}
```

Вывод на JDK 27:

```text
users: virtual=true, threadId=34
orders: virtual=true, threadId=36
payments: virtual=true, threadId=37
```

Номера `threadId` зависят от запуска.

#### Итог

Итак, мы собрали данные с трёх сервисов, используя **executor**, который создаёт для каждой задачи отдельный **virtual thread**, сам запускает его, отдаёт результат через `Future` и в `close()` ждёт завершения задач.

<a id="lesson02-close-zhdet-vse-zadachi"></a>
### `close` ждёт все задачи

**executor** нужно закрывать после работы. Удобнее всего писать `try-with-resources` , потому что тогда **executor** закрывается используемые ресурсы сам.
- Это возможно, потому что интерфейс `java.util.concurrent.ExecutorService` наследует `AutoCloseable`. Метод `close()` появился в нём в Java 19. 
  - Javadoc описывает его так: «Initiates an orderly shutdown in which previously submitted tasks are executed, but no new tasks will be accepted. This method waits until all tasks have completed execution and the executor has terminated».

- Метод запрещает принимать новые задачи.
- Затем он ждёт, пока завершатся все уже принятые задачи.
- В классе `ThreadPerTaskExecutor` метод `close()` вызывает закрытый метод `awaitTermination()`, который ждёт завершения всех потоков **executor**.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `ExecutorService` и нажми `Ctrl+B`, затем найди метод `close()`. Реализацию для **virtual threads** открывает `Ctrl+Alt+B` на методе `close()`, если выбрать класс `ThreadPerTaskExecutor`.

Пример запускает задачу, которая спит 300 миллисекунд, и проверяет флаг после выхода из `try`.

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

Итак, мы закрыли **ExecutorService** через `try-with-resources` . 
 - Метод `close()` объявлен в интерфейсе `ExecutorService` и ждёт завершения всех задач.

<a id="lesson02-imena-v-executor"></a>
### Как назначить имена `виртуальным потокам` при использовании `ExecutorService`

Метод `Executors.newVirtualThreadPerTaskExecutor()` создаёт потоки без имени. 
- Иногда в логах нужны понятные имена потоков. 
- Тогда **factory** с именами передают в **ExecutorService** самостоятельно.

Для этого есть статический метод `Executors.newThreadPerTaskExecutor(ThreadFactory threadFactory)`. 
- Метод объявлен в классе `java.util.concurrent.Executors` и появился в Java 21. 
 - Javadoc описывает его так: «Creates an ExecutorService that starts a new Thread for each task. The number of threads created by the ExecutorService is unbounded».

- Метод принимает любую **factory**.
- Если передать **factory** из `Thread.ofVirtual().name("news-", 0).factory()`, то **ExecutorService** будет создавать **virtual threads** с именами `news-0`, `news-1` и так далее.

Пример создаёт **ExecutorService** с такой **factory** и печатает имя потока задачи.

```java

public static void main(String[] args) throws Exception {
    
    ThreadFactory factory = Thread.ofVirtual().name("news-", 0).factory();
    
    try (ExecutorService ExecutorService = Executors.newThreadPerTaskExecutor(factory)) {
        String name = ExecutorService.submit(() -> Thread.currentThread().getName()).get();

        System.out.println("имя потока задачи: " + name);
    }
}
```

Вывод:

```text
имя потока задачи: news-0
```

Итак, мы задали имена потоков в **ExecutorService**. 
- **factory** мы получили методом `factory()` интерфейса **Thread.Builder**, а **ExecutorService** создали методом `Executors.newThreadPerTaskExecutor`.

- В классе `StructuredReportService` (см. текущий проект) стоят **factory** с префиксами `report-` и `news-`. Поэтому в логах видны понятные имена потоков.

[↑ К оглавлению](#toc)

<a id="lesson02-vyvody"></a>
## Выводы

- Основной способ создать **virtual thread** это **Thread.Builder**, который возвращает метод `Thread.ofVirtual()`.
- Метод `start` создаёт и запускает **virtual thread**. 
- Метод `unstarted` только создаёт **virtual thread** в состоянии **NEW**.
- Метод `Thread.startVirtualThread` делает то же, что `Thread.ofVirtual().start(task)`, но без настроек.

- **factory** типа `ThreadFactory` задаёт общие настройки, например имена **virtual thread** со счётчиком. Сама **factory** **virtual threads** не запускает.
- `Executors.newVirtualThreadPerTaskExecutor()` запускает новый **virtual thread** на каждую задачу.
- Метод `close()` у **ExecutorService** ждёт завершения всех задач.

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
- Четвёртый способ это **ExecutorService** `Executors.newVirtualThreadPerTaskExecutor()`.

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

Нужные приёмы показаны в теории этого урока. Смотрите разделы «Имя потока», «Короткий способ», «**factory**» и «Один поток на задачу в **ExecutorService**».

Результат задачи из **ExecutorService** приходит через `Future`. Раздел «`close` ждёт все задачи» показывает, как закрыть **ExecutorService**.

[↑ К оглавлению](#toc)
