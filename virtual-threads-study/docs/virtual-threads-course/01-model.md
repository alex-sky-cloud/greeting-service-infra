# Тема 01. Платформенный и виртуальный поток

> **Статус:** теория · **Дальше:** интервью в чате, затем [практика](01-model-tasks.md)

Тема объясняет, чем виртуальный поток отличается от платформенного. Оба потока — объекты `java.lang.Thread`, и код в них пишется одинаково. Разница в том, кто держит поток операционной системы (ОС) и когда этот поток ОС освобождается.

---

## Оглавление

- [1. Платформенный поток](#1-платформенный-поток)
- [2. Виртуальный поток и носитель](#2-виртуальный-поток-и-носитель)
- [3. Блокировка освобождает носитель](#3-блокировка-освобождает-носитель)
- [4. Планировщик](#4-планировщик)
- [5. Как создать виртуальный поток](#5-как-создать-виртуальный-поток)
- [Вопросы для интервью](#вопросы-для-интервью)

---

## 1. Платформенный поток

**Аналогия:**

У фирмы штатные водители, и у каждого своя машина. Водитель занят заказом от начала до конца, даже когда стоит у склада и ждёт погрузки.

Машины дорогие, поэтому их мало. Заказы, которым не хватило машины, ждут в очереди.

**Как это устроено в коде:**

- **Водитель с машиной** — платформенный поток. Он работает поверх одного потока ОС от старта до завершения.
- **Дорогая машина** — поток ОС. ОС выделяет ему стек фиксированного размера (обычно около мегабайта) и сама переключает такие потоки.
- **Ожидание у склада** — блокирующий вызов. Пока платформенный поток ждёт ответа сети, его поток ОС ничего не вычисляет, но и другой работы не берёт.
- **Очередь заказов** — пул потоков. Потоков в пуле мало, поэтому задачи ждут, пока какой-нибудь поток освободится.

JEP 444 так определяет платформенный поток:

- Источник: https://openjdk.org/jeps/444

> A platform thread runs Java code on an underlying OS thread and captures the OS thread for the code's entire lifetime. The number of platform threads is limited to the number of OS threads.

RU:

> Платформенный поток выполняет Java-код на нижележащем потоке ОС и захватывает этот поток ОС на всё время жизни кода. Число платформенных потоков ограничено числом потоков ОС.

**Правило:** платформенный поток занимает поток ОС на всё время жизни, поэтому таких потоков мало, а блокировка простаивает вместе с потоком ОС.

---

## 2. Виртуальный поток и носитель

**Аналогия:**

Фирма переходит на такси. Заказов тысячи, машин несколько, и диспетчер сажает заказ в свободную машину.

Если заказ ждёт погрузки, машина уезжает к другому заказу. Когда груз готов, заказ садится в любую свободную машину.

**Как это устроено в коде:**

- **Заказ** — виртуальный поток. Это тоже объект `java.lang.Thread`, но своего потока ОС у него нет.
- **Машина** — поток-носитель (**carrier**). Это платформенный поток планировщика, на котором виртуальный поток выполняется в данный момент.
- **Посадка** — монтирование (**mount**). Планировщик JDK начинает выполнять виртуальный поток на носителе.
- **Высадка на время ожидания** — размонтирование (**unmount**). Виртуальный поток сходит с носителя, и носитель берёт другой виртуальный поток.
- **Багаж заказа** — стек виртуального потока. JVM хранит кадры этого стека в куче как обычные объекты, поэтому стек занимает столько памяти, сколько реально нужно, и переживает смену носителя.
- **Тысячи заказов на несколько машин** — модель M:N. Планировщик выполняет M виртуальных потоков на N потоках ОС, причём M намного больше N.

![Виртуальные потоки в куче и носители планировщика](images/01-platform-vs-virtual.png)

**Что показывает рисунок:**

1. В нижнем блоке каждый платформенный поток (`report-1`, `report-2`) привязан к своему потоку ОС со стеком около мегабайта. Поток, который ждёт ответа сети, держит поток ОС всё время ожидания.
2. В верхнем блоке потоки `order-1` и `order-2` готовы работать и стоят в очереди планировщика. Планировщик монтирует их на носители `worker-1` и `worker-2`, а каждый носитель — это поток ОС.
3. Поток `order-3` ждёт ответа. Его стек лежит в куче, и носитель он не занимает. Поэтому виртуальных потоков может быть намного больше, чем носителей.

```java
Thread order = Thread.ofVirtual().name("order-1").start(() ->
        System.out.println(Thread.currentThread()));
order.join();
// VirtualThread[#35,order-1]/runnable@ForkJoinPool-1-worker-1
```

**Разбор:**

- `VirtualThread[#35,order-1]` — сам виртуальный поток: его номер и имя.
- `@ForkJoinPool-1-worker-1` — носитель, на котором виртуальный поток выполнялся в момент печати. Эту часть добавляет только метод `toString()`.
- Метод `Thread.currentThread()` возвращает виртуальный поток, а не носитель. Получить носитель из кода нельзя, и это сделано намеренно.

![Монтирование и размонтирование на одном носителе](images/01-mount-unmount.png)

**Что показывает рисунок:**

1. Планировщик монтирует `order-1` на носитель `worker-1`.
2. Поток `order-1` вызывает `socket.read()`, а данных ещё нет. JDK размонтирует `order-1`, и кадры его стека остаются в куче.
3. Носитель `worker-1` свободен, поэтому планировщик монтирует на него `order-2`.
4. Когда данные приходят, JDK ставит `order-1` в очередь планировщика. Планировщик монтирует `order-1` на любой свободный носитель, и поток продолжает выполнение сразу после `read()`.

JEP 491 описывает монтирование и размонтирование так:

- Источник: https://openjdk.org/jeps/491

> To run code in a virtual thread, the JDK's scheduler assigns the virtual thread for execution on a platform thread by mounting the virtual thread on the platform thread. This makes the platform thread become the carrier of the virtual thread. Later, after running some code, the virtual thread can unmount from its carrier. At that point the platform thread is released so that the JDK's scheduler can mount a different virtual thread on it, thereby making it a carrier again.

RU:

> Чтобы выполнить код в виртуальном потоке, планировщик JDK назначает виртуальный поток на выполнение на платформенном потоке, монтируя виртуальный поток на платформенный. Это делает платформенный поток носителем виртуального. Позже, выполнив часть кода, виртуальный поток может размонтироваться с носителя. В этот момент платформенный поток освобождается, и планировщик JDK может смонтировать на него другой виртуальный поток, снова сделав его носителем.

JEP 444 объясняет, где хранится стек виртуального потока:

- Источник: https://openjdk.org/jeps/444

> The stacks of virtual threads are stored in Java's garbage-collected heap as stack chunk objects. The stacks grow and shrink as the application runs, both to be memory-efficient and to accommodate stacks of depth up to the JVM's configured platform thread stack size.

RU:

> Стеки виртуальных потоков хранятся в куче Java, которую обслуживает сборщик мусора, в виде объектов stack chunk. Стеки растут и сжимаются по ходу работы приложения: так они расходуют память экономно и при этом вмещают стек глубиной вплоть до размера стека платформенного потока, заданного в JVM.

Javadoc класса `Thread` в Java SE 27 говорит, что код не видит носитель:

- Источник: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html

> Virtual threads typically employ a small set of platform threads used as carrier threads. Locking and I/O operations are examples of operations where a carrier thread may be re-scheduled from one virtual thread to another. Code executing in a virtual thread is not aware of the underlying carrier thread. The currentThread() method, used to obtain a reference to the current thread, will always return the `Thread` object for the virtual thread.

RU:

> Виртуальные потоки обычно используют небольшой набор платформенных потоков в качестве потоков-носителей. Блокировки и операции ввода-вывода — примеры операций, при которых поток-носитель может быть переключён с одного виртуального потока на другой. Код, выполняющийся в виртуальном потоке, не знает о нижележащем потоке-носителе. Метод currentThread(), которым получают ссылку на текущий поток, всегда возвращает объект `Thread` виртуального потока.

**Правило:** виртуальный поток выполняется на носителе только тогда, когда ему есть что выполнять; всё остальное время его стек лежит в куче.

---

## 3. Блокировка освобождает носитель

**Аналогия:**

Десять тысяч заказов, и каждый секунду ждёт погрузки. Машин восемь.

Если бы машина стояла вместе с заказом, работа заняла бы двадцать минут. Машины не стоят, поэтому все заказы закрываются примерно за секунду.

**Как это устроено в коде:**

- **Ожидание погрузки** — блокирующий вызов JDK, например `Thread.sleep`, чтение из сокета, `BlockingQueue.take()` или ожидание блокировки.
- **Машина уезжает** — JDK размонтирует виртуальный поток, и носитель берёт следующий.
- **Груз готов** — блокирующая операция завершилась, и JDK снова отдаёт виртуальный поток планировщику.
- **Для кода ничего не меняется** — вызов выглядит как обычный блокирующий вызов, и писать колбэки не нужно.

```java
long start = System.nanoTime();
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int index = 0; index < 10_000; index++) {
        executor.submit(() -> {
            // Thread.sleep — имитация ожидания ответа от базы данных
            Thread.sleep(Duration.ofSeconds(1));
            return null;
        });
    }
}
System.out.println((System.nanoTime() - start) / 1_000_000 + " ms");
// 1066 ms — запуск на JDK 27.0.1.1, 8 ядер
```

**Разбор:**

- `Thread.sleep` — это имитация ожидания ответа от базы данных. Десять тысяч виртуальных потоков ждут по секунде, а вся работа заняла чуть больше секунды. Носителей восемь, и ни один носитель не простаивал вместе с ждущим потоком.
- Метод `newVirtualThreadPerTaskExecutor()` создаёт новый виртуальный поток на каждую задачу.
- Блок `try`-with-resources вызывает `close()`, а `close()` ждёт завершения всех задач. Поэтому отдельный `awaitTermination` не нужен.

JEP 444 описывает, что происходит при блокировке:

- Источник: https://openjdk.org/jeps/444

> Typically, a virtual thread will unmount when it blocks on I/O or some other blocking operation in the JDK, such as `BlockingQueue.take()`. When the blocking operation is ready to complete (e.g., bytes have been received on a socket), it submits the virtual thread back to the scheduler, which will mount the virtual thread on a carrier to resume execution.

RU:

> Обычно виртуальный поток размонтируется, когда блокируется на вводе-выводе или другой блокирующей операции JDK, например `BlockingQueue.take()`. Когда блокирующая операция готова завершиться (например, из сокета получены байты), она снова отдаёт виртуальный поток планировщику, и тот монтирует его на носитель, чтобы продолжить выполнение.

**Внимание:**

Иногда виртуальный поток при блокировке не может сойти с носителя. Такую ситуацию называют закреплением (**pinning**). В JDK 27 случаев закрепления осталось мало, их разбирает тема 03.

**Правило:** блокировать виртуальный поток дёшево, потому что блокируется задача, а поток ОС берёт другую задачу.

---

## 4. Планировщик

**Аналогия:**

Диспетчер держит столько машин, сколько полос на дороге, то есть по числу ядер. Заказы он раздаёт по очереди.

Отобрать машину у заказа посреди поездки диспетчер не может. Машина освобождается, только когда заказ сам останавливается и ждёт.

**Как это устроено в коде:**

- **Диспетчер** — планировщик `virtual threads` JDK. Это отдельный `ForkJoinPool` в режиме FIFO, а не общий `ForkJoinPool.commonPool()`.
- **Число машин** — параллелизм планировщика. По умолчанию он равен числу доступных процессоров, а системное свойство `jdk.virtualThreadScheduler.parallelism` его меняет.
- **Запасные машины** — компенсация. Некоторые операции, например многие операции с файлами, занимают все число доступных `carrier threads`, которые являются обертками над потоками ОС.
    - На время такой операции **планировщик** `virtual threads` временно может добавить еще один `carrier thread`, запросив его у ОС.
    - Верхнюю границу количества, для дополнительного создания новых `carrier threads` задаёт свойство `jdk.virtualThreadScheduler.maxPoolSize`, по умолчанию 256.
- **Нельзя отобрать машину** (то есть поток-носитель) у `virtual threads`, если он долго выполняется, то есть `нет вытеснения по времени` (**time sharing**).
    - `Виртуальный поток`, который выполняет работу долго и при этом не уступает носитель, держит `поток-носитель` до первой блокирующей операции — когда он паркуется и размонтируется, — либо до завершения.


![Без вытеснения по времени: quick ждёт, пока busy отпустит носитель](images/01-no-time-sharing.png)

**Что показывает рисунок:**

1. Программа запущена с одним носителем. Планировщик монтирует `busy` на `worker-1` в момент 0 мс.
2. Поток `busy` секунду считает в цикле без блокировок.
3. Через 50 мс поток `quick` готов работать и ждёт в очереди планировщика.
4. Планировщик не отбирает носитель у `busy` по таймеру. Поэтому `quick` получает носитель только в момент 1007 мс, когда `busy` закончил.

Запуск на JDK 27.0.1.1 с одним носителем: `-Djdk.virtualThreadScheduler.parallelism=1 -Djdk.virtualThreadScheduler.maxPoolSize=1`.

```java
long start = System.nanoTime();
Thread busy = Thread.ofVirtual().start(() -> {
    long end = System.nanoTime() + 1_000_000_000L;

    // секунда счёта без блокировок
    while (System.nanoTime() < end) {
      // Подсказка JVM: поток в активном ожидании, обычно вставляет PAUSE, чтобы не жечь CPU
        Thread.onSpinWait();
    }
});
Thread.sleep(50);
Thread quick = Thread.ofVirtual().start(() ->
        System.out.println("quick: " + (System.nanoTime() - start) / 1_000_000 + " ms"));
busy.join();
quick.join();
// quick: 1007 ms
```

**Разбор:**

- Поток `quick` ничего не считает, но ждал секунду, потому что единственный носитель занимал `busy`.
- С носителями по числу ядер произойдёт то же самое, если одновременно считают больше потоков, чем ядер.

JEP 444 описывает планировщик и отсутствие вытеснения:

- Источник: https://openjdk.org/jeps/444

> The JDK's virtual thread scheduler is a work-stealing `ForkJoinPool` that operates in FIFO mode. The parallelism of the scheduler is the number of platform threads available for the purpose of scheduling virtual threads. By default it is equal to the number of available processors, but it can be tuned with the system property `jdk.virtualThreadScheduler.parallelism`.
>
> …
>
> The scheduler does not currently implement time sharing for virtual threads.

RU:

> Планировщик виртуальных потоков JDK — это `ForkJoinPool` с перехватом работы (work-stealing), работающий в режиме FIFO. Параллелизм планировщика — число платформенных потоков, доступных для планирования виртуальных потоков. По умолчанию он равен числу доступных процессоров, но его можно настроить системным свойством `jdk.virtualThreadScheduler.parallelism`.
>
> …
>
> Планировщик в настоящее время не реализует разделение времени (time sharing) для виртуальных потоков.

JEP 444 описывает компенсацию. Пример `Object.wait()` в этой цитате устарел: после JEP 491 метод `Object.wait()` освобождает носитель, это разбирает тема 03. Файловые операции по-прежнему занимают носитель и вызывают компенсацию.

- Источник: https://openjdk.org/jeps/444

> However, some blocking operations in the JDK do not unmount the virtual thread, and thus block both its carrier and the underlying OS thread. This is because of limitations at either the OS level (e.g., many filesystem operations) or the JDK level (e.g., Object.wait() ). The implementations of these blocking operations compensate for the capture of the OS thread by temporarily expanding the parallelism of the scheduler. Consequently, the number of platform threads in the scheduler's ForkJoinPool may temporarily exceed the number of available processors. The maximum number of platform threads available to the scheduler can be tuned with the system property jdk.virtualThreadScheduler.maxPoolSize .

RU:

> Однако некоторые блокирующие операции JDK не размонтируют виртуальный поток и поэтому блокируют и его носитель, и нижележащий поток ОС. Причина — ограничения на уровне ОС (например, многие операции с файловой системой) или на уровне JDK (например, Object.wait()). Реализации этих блокирующих операций компенсируют захват потока ОС, временно увеличивая параллелизм планировщика. Поэтому число платформенных потоков в `ForkJoinPool` планировщика может временно превышать число доступных процессоров. Максимальное число платформенных потоков планировщика настраивается системным свойством jdk.virtualThreadScheduler.maxPoolSize.

Javadoc класса `Thread` в Java SE 27 называет значение `maxPoolSize` по умолчанию:

- Источник: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html

> jdk.virtualThreadScheduler.maxPoolSize The maximum number of platform threads available to the scheduler. It defaults to 256.

RU:

> jdk.virtualThreadScheduler.maxPoolSize — максимальное число платформенных потоков, доступных планировщику. По умолчанию 256.

**Правило:** носителей столько, сколько ядер; поток, который долго считает, держит носитель целиком, потому что вытеснения по времени нет.

---

## 5. Как создать виртуальный поток

**Аналогия:**

Заказ можно оформить тремя способами: позвонить диспетчеру самому, заполнить бланк с шаблоном номера или сдать пачку заказов в окно приёма.

Каждый заказ всё равно поедет отдельно.

**Как это устроено в коде:**

- **Позвонить самому** — `Thread.startVirtualThread(runnable)`. Метод создаёт и сразу запускает один виртуальный поток.
- **Бланк с шаблоном** — `Thread.ofVirtual()`. Метод возвращает строитель `Thread.Builder.OfVirtual`, который задаёт имя потока и создаёт поток методами `start` и `unstarted` или фабрику потоков методом `factory()`.
- **Окно приёма** — `Executors.newVirtualThreadPerTaskExecutor()`. Этот `ExecutorService` создаёт новый виртуальный поток на каждую задачу.
- **Конструктор `new Thread(...)`** — всегда создаёт платформенный поток.

```java
Thread.Builder builder = Thread.ofVirtual().name("loader-", 1);
Thread first = builder.start(() -> {});
Thread second = builder.unstarted(() -> {});
System.out.println(first.getName() + " " + second.getName());
// loader-1 loader-2

System.out.println(first.isVirtual() + " " + first.isDaemon());
// true true

Thread unnamed = Thread.startVirtualThread(() -> {});
System.out.println("'" + unnamed.getName() + "'");
// ''

second.setPriority(Thread.MAX_PRIORITY);
System.out.println(second.getPriority());
// 5

second.setDaemon(false);
// IllegalArgumentException: 'false' not legal for virtual threads
```

**Разбор:**

- Вызов `name("loader-", 1)` задаёт префикс и начальный номер. Каждый следующий поток этого строителя получает следующий номер.
- Метод `unstarted` создаёт поток без запуска, а `start()` вызывают позже.
- Виртуальный поток всегда **daemon**. JVM не ждёт daemon-потоки при завершении, поэтому `main` должен дождаться виртуальных потоков сам: через `join()` или через `close()` у executor.
- Приоритет виртуального потока всегда `NORM_PRIORITY`, то есть 5. Метод `setPriority` ничего не меняет.
- Имени по умолчанию нет. Для логов и дампов потоков имя задают явно.
- 
---

## Пример: три сервиса параллельно

Веб-клиент запрашивает данные из трёх сервисов: валют, платежей и пользователей. Каждый запрос — это сетевое ожидание, поэтому три вызова удобно выполнить параллельно в отдельных виртуальных потоках.

```java
record Dashboard(String rates, String payments, String users) {}

Dashboard loadDashboard(String userId) throws Exception {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        Future<String> rates = executor.submit(() -> currencyClient.getRates());
        Future<String> payments = executor.submit(() -> paymentsClient.getHistory(userId));
        Future<String> users = executor.submit(() -> usersClient.getProfile(userId));

        return new Dashboard(rates.get(), payments.get(), users.get());
    }   // close() ждёт завершения всех трёх задач
}
```

**Разбор шагов:**

1. `newVirtualThreadPerTaskExecutor()` создаёт `executor` без пула `платформенных потоков`: каждый `submit` получает свой новый `виртуальный поток`.
2. Три `submit` запускают три задачи почти одновременно. Каждая уходит в сеть и блокируется на чтении сокета.
3. Пока поток ждёт ответа, JDK размонтирует его, и поток-носитель берёт следующую задачу. Три ожидания идут параллельно, а не по очереди.
4. `get()` на каждом `Future` ждёт результат своей задачи и возвращает его. Порядок вызовов `get()` не влияет на порядок выполнения — задачи уже запущены.
5. `try-with-resources` вызывает `close()`, который ждёт завершения всех задач. Отдельный `awaitTermination` не нужен.
6. Общее время равно самому долгому запросу, а не сумме трёх. Если каждый сервис отвечает 200 мс, весь дашборд соберётся примерно за 200 мс вместо 600.

Если нужен результат всех задач сразу, вместо трёх `submit` можно взять `invokeAll`, который возвращает список `Future` в том же порядке, что и задачи.


---

Javadoc класса `Thread` в Java SE 27 описывает имя, daemon и приоритет:

- Источник: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html

> Virtual threads do not have a thread name by default. The `getName` method returns the empty string if a thread name is not set.
>
> Virtual threads are daemon threads and so do not prevent the shutdown sequence from beginning. Virtual threads have a fixed thread priority that cannot be changed.

RU:

> У виртуальных потоков по умолчанию нет имени. Метод `getName` возвращает пустую строку, если имя потока не задано.
>
> Виртуальные потоки — daemon-потоки, поэтому они не мешают началу последовательности завершения JVM. У виртуальных потоков фиксированный приоритет, который нельзя изменить.

Javadoc метода `Executors.newVirtualThreadPerTaskExecutor()` в Java SE 27:

- Источник: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Executors.html#newVirtualThreadPerTaskExecutor()

> Creates an Executor that starts a new virtual Thread for each task. The number of threads created by the Executor is unbounded.

RU:

> Создаёт `Executor`, который запускает новый виртуальный `Thread` для каждой задачи. Число потоков, создаваемых этим `Executor`, не ограничено.

**Правило:** виртуальный поток создают через `Thread.ofVirtual()` или через executor «поток на задачу»; такой поток всегда daemon, а имя у него появляется, только если его задали.

---

## Вопросы для интервью

1. Интернет-магазин обрабатывает HTTP-запрос `GET /orders/4812` в отдельном платформенном потоке. 
  - Метод `OrderService.findById` читает из PostgreSQL через JDBC заказ: номер, статус и сумму; из 80 мс обработки 76 мс уходит на ожидание PostgreSQL.
  - Команда решила перевести сервис с пула `Executors.newFixedThreadPool(200)` на новую возможность JDK: на каждый HTTP-запрос создавать виртуальный поток через `Executors.newVirtualThreadPerTaskExecutor()`.
  - Что происходит с потоком операционной системы, пока JDBC ждёт PostgreSQL, если запрос выполняется на `платформенном потоке из пула`, и что происходит с потоком операционной системы, если тот же запрос выполняется на `виртуальном потоке`?
2. `Виртуальный поток` `order-1` вызвал `socket.read()`, и данных ещё нет. Через 30 мс данные пришли. Где всё это время хранились локальные переменные `order-1` и на каком носителе он продолжит работу?
3. Виртуальный поток создан через `Thread.ofVirtual().name("order-1")` и сейчас выполняется на носителе `ForkJoinPool-1-worker-1`. Код внутри потока печатает `Thread.currentThread().getName()`.
  - Метод `toString()` того же потока печатает `VirtualThread[#35,order-1]/runnable@ForkJoinPool-1-worker-1`.
  - Что вернёт `getName()`: `order-1` или имя носителя `ForkJoinPool-1-worker-1`? Почему `currentThread()` возвращает виртуальный поток, а не носитель?
4. На машине с 8 ядрами код отправляет 10 000 задач в `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача вызывает `Thread.sleep(Duration.ofSeconds(1))`. `Thread.sleep` — это имитация ожидания ответа от базы данных. Настройки планировщика не меняли.
  - Цикл `submit` уже закончился. Все 10 000 виртуальных потоков запущены и сейчас ждут ответ базы. Метод `close()` ждёт, пока они дождутся ответа.
  - Сколько носителей держит планировщик по умолчанию на этой машине с 8 ядрами? Вся работа уложится примерно в одну секунду или растянется на тысячи секунд?
5. Приложение с одним носителем запустило виртуальный поток `busy`, который две секунды считает в цикле без блокировок. Через 10 мс запустили поток `quick`, которому нужно только напечатать строку. Когда `quick` напечатает строку и почему?
6. Виртуальный поток читает большой файл. В отличие от `Thread.sleep`, многие файловые операции не размонтируют виртуальный поток: носитель и поток ОС заняты, пока чтение не закончится.
  - Остальные виртуальные потоки в это время готовы работать и ждут носитель.
  - Что делает планировщик, чтобы они не остановились? Какое свойство и какое значение по умолчанию ограничивают число запасных носителей?
7. Метод `main` создаёт виртуальный поток через `Thread.startVirtualThread`, поток печатает отчёт, а `main` сразу завершается. Почему отчёт может не напечататься и как это исправить?
8. Разработчик пишет `new Thread(() -> loadReport())` и ожидает виртуальный поток. Какой поток он получит и какими способами создать виртуальный поток с именем `loader-1`?

---

**Практика:** [01-model-tasks.md](01-model-tasks.md)
