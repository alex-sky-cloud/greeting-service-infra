# Урок 1. **virtual thread** и **platform thread**

После урока вы сможете объяснить, чем **virtual thread** отличается от **platform thread**. Вы узнаете, что такое **carrier thread** и что значат **mount** и **unmount**.

<a id="toc"></a>
## Оглавление

- [Жизненный цикл потока](#lesson01-zhiznennyy-tsikl-potoka)
  - [Шесть состояний потока](#lesson01-shest-sostoyaniy-potoka)
  - [Переходы между состояниями](#lesson01-perekhody-mezhdu-sostoyaniyami)
  - [Состояния virtual thread](#lesson01-sostoyaniya-virtual-thread)
- [Теория](#lesson01-teoriya)
  - [Два вида потоков](#lesson01-dva-vida-potokov)
  - [platform thread](#lesson01-platform-thread)
  - [virtual thread](#lesson01-virtual-thread)
  - [daemon и имя](#lesson01-daemon-i-imya)
  - [mount и carrier thread](#lesson01-mount-i-carrier-thread)
  - [Много virtual threads на немногих carrier threads](#lesson01-mnogo-virtual-threads-na-nemnogikh-carrier-threads)
  - [unmount при blocking](#lesson01-unmount-pri-blocking)
  - [Когда virtual threads уместны](#lesson01-kogda-virtual-threads-umestny)
- [Выводы](#lesson01-vyvody)
- [Ссылки](#lesson01-ssylki)
- [Пример в тестах](#lesson01-primer-v-testakh)
- [Задание](#lesson01-zadanie)

<a id="lesson01-zhiznennyy-tsikl-potoka"></a>
## Жизненный цикл потока

Жизненный цикл потока это путь потока от создания до завершения. На этом пути поток меняет состояние. Состояние показывает, что поток делает сейчас. Метод `getState()` возвращает текущее состояние. Эта тема часто встречается на собеседовании. Она же нужна для понимания **virtual thread**.

<a id="lesson01-shest-sostoyaniy-potoka"></a>
### Шесть состояний потока

У потока шесть состояний. Они описаны в Javadoc перечисления `Thread.State`.

- **NEW**. Поток создан, но ещё не запущен. Javadoc: «a thread which has not yet started».
- **RUNNABLE**. Поток может выполняться в JVM. Javadoc: «a thread executing in the Java virtual machine».
- **BLOCKED**. Поток ждёт **monitor** блока или метода `synchronized`.
- **WAITING**. Поток ждёт без ограничения времени. Он попадает сюда через `wait()` без таймаута, `join()` без таймаута или `LockSupport.park()`.
- **TIMED_WAITING**. Поток ждёт не дольше заданного времени. Он попадает сюда через `sleep(ms)`, `wait(ms)`, `join(ms)`, `LockSupport.parkNanos()` или `LockSupport.parkUntil()`.
- **TERMINATED**. Поток завершил выполнение. Это происходит после конца `run()`.

**RUNNABLE** в Java объединяет два случая:
 - Поток готов к выполнению и ждёт процессор. 
 - Или поток уже выполняется на процессоре. 
 - Сюда же попадает ожидание ввода-вывода на уровне ОС.

![Thread lifecycle: six states and transitions between them](images/lesson01-thread-lifecycle.png)

*Шесть состояний потока и переходы между ними.*

<a id="lesson01-perekhody-mezhdu-sostoyaniyami"></a>
### Переходы между состояниями

- Вызов `start()` переводит поток из **NEW** в **RUNNABLE**.
- Поток можно запустить только один раз. Повторный `start()` бросает `IllegalThreadStateException`.
- Из **RUNNABLE** поток уходит в **BLOCKED**, **WAITING** или **TIMED_WAITING**, когда начинает ждать.
- Когда ожидание закончилось, поток возвращается в **RUNNABLE**.
- Из **RUNNABLE** поток переходит в **TERMINATED**, когда заканчивается `run()`.
- Обратного перехода из **TERMINATED** нет.

Пример показывает путь **NEW**, **RUNNABLE**, **TERMINATED** и повторный `start()`.

```java

public static void main(String[] args) throws InterruptedException {

    AtomicBoolean stop = new AtomicBoolean();

    Thread worker = Thread.ofPlatform()
            .unstarted(() -> { // подготовили к запуску платформенный поток, но не запустили
                // while — это рабочий цикл потока: когда ты позже вызовешь worker.start(),
                // поток начнёт крутиться в нём, пока другой поток не установит stop в true
                while (!stop.get()) {
                    // подсказка JVM/CPU, что поток сейчас занят ожиданием и не может продвинуться дальше; это busy-waiting, а не сон
                    // в этом месте worker не будет в WAITING и не в BLOCKED, он будет `RUNNABLE`*/                   
                    Thread.onSpinWait();
                }
            });

    System.out.println("до start():    " + worker.getState());
    worker.start(); //запустили платформенный поток
    Thread.sleep(100); //имитируем задержку, будт поток выполняет вычисления, поставленной задачи

    System.out.println("после start(): " + worker.getState());
    stop.set(true); // меняем флаг, чтобы остановить цикл while в задаче потока (см.выше)
    worker.join();

    System.out.println("после join():  " + worker.getState());

    try {
        worker.start(); // пробуем повторный start потока, который перешел в состояние `terminated`
    } catch (IllegalThreadStateException error) {
        System.out.println("повторный start(): " + error.getClass().getSimpleName());
    }
}
```

Вывод:

```text

до start():    NEW
после start(): RUNNABLE
после join():  TERMINATED
повторный start(): IllegalThreadStateException

```

Перед проверкой состояния пример ждёт `100 миллисекунд`. 
 - За это время поток успевает перейти в нужное состояние. Поэтому вывод не зависит от запуска.

Состояние **TIMED_WAITING** видно у потока внутри `sleep`.

```java

public static void main(String[] args) throws InterruptedException {
    Object monitor = new Object();
    Thread holder = Thread.ofPlatform().start(() -> {
        synchronized (monitor) { // поток `holder` захватил монитор
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    });
    Thread.sleep(100);

    Thread waiter = Thread.ofPlatform().start(() -> {
        synchronized (monitor) {
            System.out.println("waiter вошёл в synchronized");
        }
    });
    Thread.sleep(100);
    // Благодаря sleep(100) waiter уже запущен и ждёт monitor,
    // поэтому getState() возвращает BLOCKED.
    // join() ниже нужен, чтобы main не завершился раньше waiter
    // и его более поздний вывод тоже попал в консоль,
    // показывая порядок состояний потока waiter.
    System.out.println("waiter ждёт monitor: " + waiter.getState());

    holder.interrupt();
    holder.join();
    waiter.join();
}

```

Вывод:

```text
внутри sleep: TIMED_WAITING
после join(): TERMINATED
```

Состояние **BLOCKED** видно у потока, который ждёт **monitor** чужого `synchronized`.

```java
public static void main(String[] args) throws InterruptedException {
    Object monitor = new Object();
    Thread holder = Thread.ofPlatform().start(() -> {
        synchronized (monitor) {
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    });
    Thread.sleep(100);

    Thread waiter = Thread.ofPlatform().start(() -> {
        synchronized (monitor) {
            System.out.println("waiter вошёл в synchronized");
        }
    });
    Thread.sleep(100);
    System.out.println("waiter ждёт monitor: " + waiter.getState());

    holder.interrupt();
    holder.join();
    waiter.join();
}
```

Вывод:

```text
waiter ждёт monitor: BLOCKED
waiter вошёл в synchronized
```

Состояние **WAITING** видно у потока, который ждёт другой поток в `join()` без таймаута.

```java
public static void main(String[] args) throws InterruptedException {
    Thread sleeper = Thread.ofPlatform().start(() -> {
        try {
            Thread.sleep(10_000);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    });
    Thread joiner = Thread.ofPlatform().start(() -> {
        try {
            sleeper.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    });

    Thread.sleep(100);
    System.out.println("joiner ждёт в join(): " + joiner.getState());
    sleeper.interrupt();
    sleeper.join();
    joiner.join();
    System.out.println("joiner после завершения sleeper: " + joiner.getState());
}
```

Вывод:

```text
joiner ждёт в join(): WAITING
joiner после завершения sleeper: TERMINATED
```

<a id="lesson01-sostoyaniya-virtual-thread"></a>
### Состояния **virtual thread**

У **virtual thread** те же шесть состояний. Их тоже возвращает `getState()`. В `sleep` **virtual thread** находится в **TIMED_WAITING**. При этом он выполняет **unmount** и освобождает **carrier thread**.

```java
public static void main(String[] args) throws InterruptedException {
    Thread sleeper = Thread.ofVirtual().start(() -> {
        try {
            Thread.sleep(10_000);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    });

    Thread.sleep(100);
    System.out.println("virtual thread: " + sleeper);
    System.out.println("isVirtual():    " + sleeper.isVirtual());
    System.out.println("getState():     " + sleeper.getState());
    sleeper.interrupt();
    sleeper.join();
}
```

Вывод:

```text
virtual thread: VirtualThread[#25]/timed_waiting
isVirtual():    true
getState():     TIMED_WAITING
```

Номер потока и имя **carrier thread** в строке зависят от запуска.

---

- **Планировщик** `virtual thread` в JDK — это отдельный **ForkJoinPool**. 
  - Его **parallelism** по умолчанию равен `Runtime.getRuntime().availableProcessors()`. 
  - На этой машине метод вернул 8, поэтому 1000 `virtual thread` расположились на 8 **carrier thread**.

 - Это число задаётся `системным свойством` **JVM**. В `IntelliJ IDEA` его пишут в `VM options` конфигурации запуска, так же как `-Dfile.encoding`:

```shell


-Djdk.virtualThreadScheduler.parallelism=4

```

**Потолок пула** — другое системное свойство, его тоже пишут в **VM options**:

```shell

-Djdk.virtualThreadScheduler.maxPoolSize=256
```

`Без указанных` выше свойства, JDK сам ставит **parallelism** по числу процессоров:
   - **maxPoolSize** он считает как **max**(parallelism, 256). 

Считается так: 

```shell
max(8, 256) = 256

```

`8 < 256`, поэтому потолок **потоков-носителей** — 256. 
- Планировщик хочет ё8 carrier threadё, но при нужде может создать ещё, **пока** не упрётся в **256**.


 - При восьми процессорах цель — `8 carrier thread`
 - `maxPoolSize` **ограничивает** число **carrier thread**. **Без** `VM options` это 256 потоков-носителей.

---


**Выводы**

- У потока шесть состояний: **NEW**, **RUNNABLE**, **BLOCKED**, **WAITING**, **TIMED_WAITING** и **TERMINATED**.
- **RUNNABLE** объединяет готовность, выполнение на процессоре и ожидание ввода-вывода на уровне ОС.
- Поток запускается один раз. Из **TERMINATED** возврата нет.
- **virtual thread** имеет те же состояния. В `sleep` он находится в **TIMED_WAITING** и выполняет **unmount**.

[↑ К оглавлению](#toc)

<a id="lesson01-teoriya"></a>
## Теория

<a id="lesson01-dva-vida-potokov"></a>
### Два вида потоков

Поток в Java это объект класса `Thread`. Потоки бывают двух видов.

- **platform thread**
- **virtual thread**

<a id="lesson01-platform-thread"></a>
### **platform thread**

**platform thread** это тонкая обёртка над **OS thread**. Он занимает свой **OS thread** на всё время жизни. Поэтому каждый **platform thread** имеет свой **OS thread**.

<a id="lesson01-virtual-thread"></a>
### **virtual thread**

**virtual thread** тоже объект `Thread`. Он не привязан к **OS thread**. Узнать вид потока можно методом `isVirtual()`.

```java
public static void main(String[] args) throws InterruptedException {
    AtomicBoolean seenVirtual = new AtomicBoolean();
    Thread thread = Thread.ofVirtual().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
    thread.join();

    System.out.println("isVirtual() внутри virtual thread: " + seenVirtual.get());
}
```

Вывод:

```text
isVirtual() внутри virtual thread: true
```

```java

  public static void main(String[] args) throws InterruptedException {

        AtomicBoolean seenVirtual = new AtomicBoolean(false);

        Thread start = Thread.ofVirtual()
                .start(
                        () -> seenVirtual.set(
                                Thread.currentThread().isVirtual()
                        )
                );

        start.join();

        boolean equals = seenVirtual.get();
        System.out.println(equals);
    }
```

![virtual thread это объект Thread, который не привязан к OS thread](images/lesson01-virtual-thread.png)

*Объект **virtual thread** живёт в JVM и не держит **OS thread** постоянно.*

**platform thread** отвечает на тот же вопрос иначе.

```java
public static void main(String[] args) throws InterruptedException {
    AtomicBoolean seenVirtual = new AtomicBoolean(true);

    // создаем платформенный поток и проверяем, является ли он виртуальным
    Thread thread = Thread.ofPlatform().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
    thread.join();

    System.out.println("isVirtual() внутри platform thread: " + seenVirtual.get());
}
```

Вывод:

```text
isVirtual() внутри platform thread: false
```

**Разница** между **методами**:

- `ofPlatform()` создаёт обычный поток, за которым стоит отдельный поток ОС.(Последний пример это и показал)
- `ofVirtual()` создаёт лёгкий поток, которым управляет JVM. Он выполняется на carrier thread, одном из небольшого числа платформенных потоков.


![platform thread это тонкая обёртка над OS thread и занимает его на всё время жизни](images/lesson01-platform-thread.png)


- **platform thread** занимает свой **OS thread**.
    - Это соответствие один к одному.
    - Каждый живой platform thread занимает свой kernel thread на всё время жизни.
    - Создали 40 — операционная система держит 40.
    - Сотни тысяч уже обычно не получатся: у каждого OS thread большой стек и другие ресурсы ядра, процесс упрётся в лимит ОС.
    - Сорок потоков для ОС — нормальная величина. Этот потолок не равен числу ядер процессора. Ядра одни и те же, а OS thread планировщик просто по очереди на них переключает.



*Объект **platform thread** занимает свой **OS thread** на всё время жизни.*

<a id="lesson01-daemon-i-imya"></a>
### **daemon** и имя

**virtual thread** всегда **daemon**. Это значит, что JVM не ждёт его при выходе. Изменить это нельзя.

```java
public static void main(String[] args) {
    Thread thread = Thread.ofVirtual().unstarted(() -> { });

    System.out.println("isDaemon(): " + thread.isDaemon());
    try {
        thread.setDaemon(false);
    } catch (IllegalArgumentException error) {
        System.out.println("setDaemon(false): " + error.getClass().getSimpleName());
    }
}
```

Вывод:

```text
isDaemon(): true
setDaemon(false): IllegalArgumentException
```

У **virtual thread** по умолчанию пустое имя. Имя можно задать при создании, это покажет урок 2.

```java
public static void main(String[] args) {
    Thread thread = Thread.ofVirtual().unstarted(() -> { }); // `unstarted(...)` создаёт виртуальный поток, но не запускает его: объект

    // чтобы запустить, нужно будет вызвать метод start(); `unstarted` создаёт сам поток с уже переданной задачей, но пока не запускает его. То есть - это отложенный запуск

    System.out.println("имя пустое: " + thread.getName().isEmpty());
    System.out.println("длина имени: " + thread.getName().length());
}
```

Вывод:

```text
имя пустое: true
длина имени: 0
```

<a id="lesson01-mount-i-carrier-thread"></a>
### **mount** и **carrier thread**

Код **virtual thread** всё равно выполняется на **OS thread**. 
 - **scheduler** JDK выбирает для **virtual thread** некоторый **platform thread**. 
   - **планировщик виртуальных потоков** JDK, работает поверх планировщика ОС: 
     - JDK решает, на какой **platform thread**, посадить **virtual thread** , а ОС затем планирует сами **platform threads** на ядра CPU.

  -  **Mount** простыми словами означает вот что:
     - Когда Код (выполняемая задача) выполняется на **virtual thread**, то этот **виртуальный поток** сидит на **carrier thread**. 
     - Это и есть состояние **mount**. 
     - Когда задача потока закончилась (сама задача пишется через **lambda** интерфейса **Runnable**, который имеет метод run()) закончилась, поток слезает с **carrier thread**. 
     - Поэтому имя **carrier thread** можно увидеть только изнутри тела **lambda** (см. пример ниже), через `Thread.currentThread()`.
 - Выбранный **platform thread** называется **carrier thread**.


**Virtual thread** может **unmount** (размонтирован) не только после конца тела **lambda** (см. Пример ниже), но и во время её выполнения — например, когда ждёт **I/O**. 
  - Тогда **carrier** освобождается для другой задачи; 
  - когда I/O готов (запрошенные данные например из БД) для ожидающего виртуального потока, **virtual thread** снова **mount** (будет смонтирован), но возможно уже на другой **carrier**.

- После того как код задачи для виртуального потока (внутри лямбда) полностью завершилась, **virtual thread** заканчивает работу: он **unmount**(размонтируется от потока носителя) и переходит в **terminated state**. 
- То есть **unmount после завершения** — это просто финальное освобождение **carrier**, а не отдельное возобновление работы

Роль **carrier thread** выполняют потоки из **thread pool** `ForkJoinPool`. 
 - Имя **carrier thread** видно в строке `Thread.toString()` после символа `@`.

```java

public static void main(String[] args) throws InterruptedException {

  Thread studyThread = Thread.ofVirtual()
          .name("Virtual-study")
          .start(() -> {
                    System.out.println("name of virtual thread: " + Thread.currentThread().getName());
                    System.out.println("toString() with carrier thread: " + Thread.currentThread());
                  }
          );

  studyThread.join();

  System.out.println("after join: " + studyThread);
}
```

```textmate

name of virtual thread: Virtual-study
toString() with carrier thread: VirtualThread[#26,Virtual-study]/runnable@ForkJoinPool-1-worker-1
after join: VirtualThread[#26,Virtual-study]/terminated

```

Формат этой строки не входит в контракт Java. В новых версиях он может измениться. Поэтому не стройте на нём программу и используйте его только для наблюдения.

<a id="lesson01-mnogo-virtual-threads-na-nemnogikh-carrier-threads"></a>
### Много `virtual threads` на немногих `carrier threads`

Количество **carrier threads** создается в пределах ресурсов ОС, а вот **virtual threads** может быть очень много. 
 - Поэтому тысяча **virtual threads** делит между собой небольшое число **carrier threads**.

```java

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
```

Вывод:

```text

virtual threads: 1000
carrier threads: 8
carrier threads меньше, чем virtual threads: true
```

Номер и число **carrier threads** зависят от ОС, на которой произошел запуск виртуальных потоков.

![Тысяча virtual threads делит небольшое число carrier threads из thread pool ForkJoinPool](images/lesson01-carriers-forkjoinpool.png)

*Роль **carrier thread** выполняют **platform threads** из `ForkJoinPool`.*

<a id="lesson01-unmount-pri-blocking"></a>
### `unmount` при `blocking`

Когда **virtual thread** оказывается в **blocking**, например в `sleep`, он выполняет **unmount**. 
 - **carrier thread** сразу освобождается и берёт другой **virtual thread**.

Снаружи спящий **virtual thread** выглядит как обычный поток в состоянии `TIMED_WAITING`.

```java
public static void main(String[] args) throws InterruptedException {
    Thread sleeper = Thread.ofVirtual().start(() -> {
        try {
            Thread.sleep(Duration.ofSeconds(5));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    });
    Thread.sleep(Duration.ofMillis(200));

    System.out.println("состояние спящего virtual thread: " + sleeper.getState());
    sleeper.interrupt();
    sleeper.join();
}
```

Вывод:

```text
состояние спящего virtual thread: TIMED_WAITING
```

![При blocking virtual thread выполняет unmount, а его stack уходит в heap](images/lesson01-unmount-heap-stack.png)

*Спящий **virtual thread** освобождает **carrier thread**, а **stack** хранится в **heap**.*

Освобождение **carrier thread** во время сна покажет урок 3 по времени выполнения.

<a id="lesson01-kogda-virtual-threads-umestny"></a>
### Когда **virtual threads** уместны

**virtual threads** не работают быстрее **platform threads**. Они дают масштаб, а не скорость. Они подходят для задач, которые в основном ждут. Для долгих вычислений на процессоре они не нужны.

[↑ К оглавлению](#toc)

<a id="lesson01-vyvody"></a>
## Выводы

- **platform thread** занимает свой **OS thread** на всё время жизни.
- **virtual thread** не привязан к **OS thread**. Он выполняется на **OS thread** только после **mount** на **carrier thread**.
- **carrier threads** это **platform threads** из `ForkJoinPool`. Их мало, а **virtual threads** может быть очень много.
- При **blocking** происходит **unmount**, и **carrier thread** берёт другой **virtual thread**.
- **virtual threads** дают масштаб для задач, которые ждут. Они не ускоряют долгие вычисления на процессоре.

[↑ К оглавлению](#toc)

<a id="lesson01-ssylki"></a>
## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Javadoc класса Thread](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html)
- [Руководство Oracle по virtual threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

[↑ К оглавлению](#toc)

<a id="lesson01-primer-v-testakh"></a>
## Пример в тестах

Примеры лежат в классе `Lesson01ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson01/examples/Lesson01ExamplesTest.java`.

Каждый тест из этого класса показывает один тезис. Сверху вниз они идут в таком порядке.

1. `virtualThreadKnowsThatItIsVirtual` и `platformThreadKnowsThatItIsNotVirtual` показывают ответ `isVirtual()`.
2. `virtualThreadIsAlwaysDaemon` показывает, что **virtual thread** всегда **daemon**.
3. `virtualThreadHasEmptyNameByDefault` показывает пустое имя.
4. `runningVirtualThreadIsMountedOnCarrier` показывает **carrier thread** в строке потока.
5. `manyVirtualThreadsShareFewCarriers` показывает, что **carrier threads** меньше, чем потоков.
6. `sleepingVirtualThreadIsJustTimedWaiting` показывает состояние спящего потока.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson01.examples.Lesson01ExamplesTest"
```

В PowerShell перед командой нужно добавить `.\`. Все тесты должны быть зелёными.

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Чтобы запустить один тест, нажмите кнопку рядом с его методом.

[↑ К оглавлению](#toc)

<a id="lesson01-zadanie"></a>
## Задание

Нужно написать класс `ThreadKindProbe`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson01/ThreadKindProbe.java`. Каждый метод заготовки сейчас бросает `UnsupportedOperationException("TODO")`.

Метод `isVirtualInside` принимает **builder** потока. Он запускает поток из **builder**. Он возвращает то, что поток увидел через `Thread.currentThread().isVirtual()`.

Метод `isDaemonInside` делает то же самое для `isDaemon()`.

Метод `carrierNameInsideVirtualThread` запускает **virtual thread**. Он возвращает имя **carrier thread** из строки `Thread.currentThread().toString()`. Имя стоит после символа `@`.

Ответ появляется в запущенном потоке, а метод должен вернуть его в основной поток. Для этого подойдёт `AtomicBoolean` или `AtomicReference`. Перед возвратом нужно дождаться потока методом `join()`.

Тест задания называется `Lesson01ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson01/Lesson01ExerciseTest.java`. Пока заготовка не написана, он падает. Это нормально.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson01.Lesson01ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson01ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle. Если вы запускаете его иначе, откройте окно Gradle и выполните задачу `verification | exerciseTest`.

Задание принято, когда все пять тестов зелёные.

[↑ К оглавлению](#toc)
