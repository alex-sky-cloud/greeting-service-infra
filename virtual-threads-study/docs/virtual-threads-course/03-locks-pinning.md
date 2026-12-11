# Тема 03. Блокировки и закрепление

> **Статус:** теория · **Дальше:** интервью в чате, затем [практика](03-locks-pinning-tasks.md)

Тема объясняет, как виртуальный поток ведёт себя под блокировкой. В JDK 27 `synchronized` больше не держит носитель, поэтому выбор между `synchronized` и `ReentrantLock` зависит только от задачи. Закрепление (**pinning**) осталось в нескольких редких случаях, и тема показывает, как эти случаи найти.

---

## Оглавление

- [1. synchronized освобождает носитель](#1-synchronized-освобождает-носитель)
- [2. Что ещё закрепляет поток](#2-что-ещё-закрепляет-поток)
- [3. synchronized или ReentrantLock](#3-synchronized-или-reentrantlock)
- [4. Как найти закрепление](#4-как-найти-закрепление)
- [Вопросы для интервью](#вопросы-для-интервью)

---

## 1. synchronized освобождает носитель

**Аналогия:**

Заказ ждёт у шлагбаума склада, пока проедет другой заказ. Машина не стоит вместе с ним, а уезжает к следующему заказу. Когда шлагбаум откроется, заказ сядет в любую свободную машину.

**Как это устроено в коде:**

- **Шлагбаум** — монитор объекта, который захватывает `synchronized`-метод или `synchronized`-блок.
- **Заказ ждёт у шлагбаума** — виртуальный поток ждёт, пока другой поток отпустит монитор. Второй вариант: виртуальный поток уже держит монитор и блокируется внутри блока на `sleep`, I/O или `wait()`.
- **Машина уезжает** — JDK размонтирует виртуальный поток, и носитель берёт другой виртуальный поток.
- **Закрепление** — обратная ситуация. Виртуальный поток блокируется, но сойти с носителя не может, поэтому носитель простаивает вместе с ним.
- **Шлагбаум запоминает заказ, а не машину** — начиная с JDK 24 монитором владеет виртуальный поток, а не носитель. Поэтому `synchronized` больше не закрепляет виртуальный поток.

Запуск на JDK 27.0.1.1 с одним носителем (`-Djdk.virtualThreadScheduler.parallelism=1`):

```java
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int index = 0; index < 100; index++) {
        // у каждой задачи свой объект и свой монитор
        Object cell = new Object();

        executor.submit(() -> {
            synchronized (cell) {
                Thread.sleep(100);
            }
            return null;
        });
    }
}
// 114 ms, событий jdk.VirtualThreadPinned: 0
```

**Разбор:**

- Носитель один, задач 100, и каждая задача спит 100 мс внутри `synchronized`-блока.
- Если бы `synchronized` закреплял поток, задачи шли бы по очереди: 100 × 100 мс = 10 с.
- Работа заняла 114 мс. Каждая задача сошла с носителя на время `sleep`, поэтому все задачи спали одновременно.
- В тех же условиях ожидание занятого монитора и `Object.wait()` тоже дали 0 событий закрепления.

![synchronized с sleep внутри: поток сходит с носителя, а монитор остаётся у него](images/03-synchronized-unmount.png)

**Что показывает рисунок:**

1. Виртуальный поток A входит в `synchronized (cell)` и становится владельцем монитора объекта `cell`.
2. Поток A вызывает `Thread.sleep(100)` внутри блока. JDK размонтирует A, носитель `worker-1` освобождается, а монитор остаётся у A.
3. Планировщик монтирует на `worker-1` виртуальный поток B, и B выполняет свой код.
4. Когда `sleep` закончился, планировщик монтирует A на свободный носитель. Поток A продолжает работу внутри блока и при выходе из блока отпускает монитор.

JEP 491 описывает цель изменения:

- Источник: https://openjdk.org/jeps/491

> Improve the scalability of Java code that uses synchronized methods and statements by arranging for virtual threads that block in such constructs to release their underlying platform threads for use by other virtual threads. This will eliminate nearly all cases of virtual threads being pinned to platform threads, which severely restricts the number of virtual threads available to handle an application's workload.

RU:

> Улучшить масштабируемость Java-кода, использующего synchronized-методы и блоки: виртуальные потоки, заблокированные в таких конструкциях, освобождают свои платформенные потоки для других виртуальных потоков. Это устранит почти все случаи закрепления виртуальных потоков на платформенных, которое сильно ограничивает число виртуальных потоков, доступных для обработки нагрузки приложения.

JEP 491 отдельно говорит про `Object.wait()`:

- Источник: https://openjdk.org/jeps/491

> The Object.wait() method, and its timed-wait variants, will similarly unmount a virtual thread when waiting and blocking to re-acquire a monitor.

RU:

> Метод Object.wait() и его варианты с таймаутом точно так же размонтируют виртуальный поток, пока тот ждёт и пока блокируется, чтобы снова захватить монитор.

**Правило:** `synchronized` больше не закрепляет виртуальный поток, поэтому переписывать `synchronized` ради виртуальных потоков не нужно.

---

## 2. Что ещё закрепляет поток

**Аналогия:**

Если заказ ждёт, пока водитель чинит что-то внутри машины, машина уехать не может: в ней идёт работа, которую нельзя прервать.

**Как это устроено в коде:**

- **Работа внутри машины** — кадр native-кода или кадр самой JVM на стеке виртуального потока. JVM не умеет переносить такой стек в кучу, поэтому поток остаётся на носителе.
- **Native-метод или внешняя функция** — вызов через JNI или Foreign Function & Memory API. Если поток блокируется внутри такого вызова, носитель закреплён.
- **Инициализатор класса** — блокировка внутри `static { … }`. Второй случай: поток ждёт, пока другой поток закончит инициализацию того же класса.
- **Загрузка класса** — блокировка, пока JVM загружает класс при первом обращении к нему.
- **Чем это грозит** — закрепление не ломает логику программы, но занимает носители. Если закреплены все носители, остальные виртуальные потоки стоят, а планировщик не добавляет носители взамен закреплённых.

В том же запуске с одним носителем три задачи впервые обращаются к классу `Tariffs`, у которого `static`-блок спит 300 мс. JFR записал 2 события `jdk.VirtualThreadPinned` с причиной «VM call to …<clinit> on stack». Первая задача выполняла `static`-блок, а две другие ждали конца инициализации класса и не могли сойти с носителя.

![Блокировка в static-блоке закрепляет поток на носителе](images/03-pinned.png)

**Что показывает рисунок:**

1. Планировщик монтирует виртуальный поток A на `worker-1`.
2. Поток A впервые обращается к классу `Tariffs`, и JVM выполняет `static`-блок этого класса. Внутри `static`-блока поток A блокируется.
3. На стеке потока A лежит кадр JVM, поэтому A не может сойти с носителя. Носитель `worker-1` простаивает вместе с A.
4. Виртуальный поток B готов работать, но ждёт свободный носитель. Планировщик монтирует B только после того, как `static`-блок закончился.

JEP 491 перечисляет оставшиеся случаи закрепления:

- Источник: https://openjdk.org/jeps/491

> There are a few remaining cases, unrelated to the synchronized keyword, in which a virtual thread cannot unmount when blocking:
>
> - When resolving a symbolic reference (JVMS §5.4.3) to a class or interface and the virtual thread blocks while loading a class. …
> - When blocking inside a class initializer. This is also a case where the virtual thread pins the carrier due to a native frame on the stack.
> - When waiting for a class to be initialized by another thread (JVMS §5.5). This is a special case where the virtual thread blocks in the JVM, thus pinning the carrier.

RU:

> Остаётся несколько случаев, не связанных с ключевым словом synchronized, когда виртуальный поток не может размонтироваться при блокировке:
>
> - При разрешении символьной ссылки (JVMS §5.4.3) на класс или интерфейс, если виртуальный поток блокируется во время загрузки класса. …
> - При блокировке внутри инициализатора класса. Это тоже случай, когда виртуальный поток закрепляет носитель из-за native-кадра на стеке.
> - При ожидании, пока класс инициализирует другой поток (JVMS §5.5). Это особый случай: виртуальный поток блокируется в самой JVM и тем закрепляет носитель.

Java SE 27 Core Libraries, раздел «Virtual Threads», называет native-методы и внешние функции:

- Источник: https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html

> A virtual thread cannot be unmounted during blocking operations when it is pinned to its carrier. A virtual thread is pinned when it runs a native method or a foreign function (see Foreign Function and Memory API). Pinning does not make an application incorrect, but it might hinder its scalability.

RU:

> Виртуальный поток нельзя размонтировать во время блокирующих операций, если он закреплён на носителе. Виртуальный поток закреплён, когда выполняет native-метод или внешнюю функцию (см. Foreign Function and Memory API). Закрепление не делает приложение некорректным, но может мешать его масштабируемости.

JEP 444 говорит, что планировщик не компенсирует закрепление:

- Источник: https://openjdk.org/jeps/444

> The scheduler does not compensate for pinning by expanding its parallelism.

RU:

> Планировщик не компенсирует закрепление увеличением своего параллелизма.

**Правило:** в JDK 27 поток закрепляют native-код на стеке, загрузка и инициализация классов; поэтому в `static`-блоках не блокируются и не ходят в сеть.

---

## 3. synchronized или ReentrantLock

**Аналогия:**

Шлагбаум бывает простой: подъехал и ждёшь, сколько нужно. Бывает шлагбаум с табло: можно ждать не дольше минуты и поехать в объезд или пропускать машины строго по очереди.

**Как это устроено в коде:**

- **Простой шлагбаум** — `synchronized`. Код короче, а монитор освобождается сам при выходе из блока, даже если блок бросил **exception**.
- **Шлагбаум с табло** — `ReentrantLock` и другие классы пакета `java.util.concurrent.locks`:
  - `tryLock(timeout)` ждёт блокировку не дольше заданного времени и возвращает `false`, если не дождался;
  - `lockInterruptibly()` позволяет прервать ожидание блокировки через `interrupt()`;
  - `new ReentrantLock(true)` пропускает потоки в порядке очереди, а `ReadWriteLock`, `StampedLock` и `Condition` дают другие режимы.
- **Выбор** — после JEP 491 виртуальные потоки на выбор не влияют. Выбирают по тому, нужны ли таймаут, прерывание или честная очередь.
- **Короткий проезд** — блокировку держат как можно меньше. Если поток выполняет I/O под блокировкой, все остальные потоки выстраиваются в очередь, виртуальные они или платформенные.

```java
private final ReentrantLock cashbox = new ReentrantLock();

String refund(String orderId) throws InterruptedException {
    if (!cashbox.tryLock(2, TimeUnit.SECONDS)) {
        return "касса занята, возврат " + orderId + " поставлен в очередь";
    }

    try {
        terminal.refund(orderId);
        return "возврат выполнен: " + orderId;
    } finally {
        cashbox.unlock();
    }
}
```

**Разбор:**

- Касса одна, поэтому возвраты выполняются по одному.
- Если касса занята дольше 2 с, поток не ждёт бесконечно, а сразу возвращает ответ «касса занята».
- Вызов `unlock()` в `finally` обязателен для `ReentrantLock`. Без него блокировка останется захваченной, если `terminal.refund` бросит **exception**.

JEP 491 говорит, как выбирать:

- Источник: https://openjdk.org/jeps/491

> Once the synchronized keyword no longer pins virtual threads, you can choose between synchronized and the APIs in the java.util.concurrent.locks package based solely upon which best solves the problem at hand.
>
> …
>
> Use synchronized where practical, since it is more convenient and less error prone, and use ReentrantLock and the other APIs in java.util.concurrent.locks when more flexibility is required. Either way, reduce the potential for contention by narrowing the scope of locks and avoid, where possible, doing I/O or other blocking operations while holding locks.

RU:

> Раз ключевое слово synchronized больше не закрепляет виртуальные потоки, выбирать между synchronized и API пакета java.util.concurrent.locks можно только по тому, что лучше решает задачу.
>
> …
>
> Используйте synchronized, где это практично, потому что так удобнее и меньше ошибок, а ReentrantLock и другие API java.util.concurrent.locks — когда нужна бо́льшая гибкость. В любом случае уменьшайте вероятность конкуренции, сужая область блокировок, и по возможности избегайте I/O и других блокирующих операций под блокировкой.

**Правило:** по умолчанию берут `synchronized`; `ReentrantLock` берут, когда нужны таймаут, прерывание ожидания или честная очередь.

---

## 4. Как найти закрепление

**Аналогия:**

У диспетчера есть журнал. Если машина простояла с заказом дольше 20 мс, диспетчер записывает, где и почему. Ещё у диспетчера есть сводка: сколько машин работает и сколько заказов ждёт.

**Как это устроено в коде:**

- **Журнал простоев** — событие JFR `jdk.VirtualThreadPinned`:
  - событие включено по умолчанию с порогом 20 мс;
  - поле `blockingOperation` называет операцию, на которой поток стоял, а поле `pinnedReason` — причину, по которой поток не сошёл с носителя. Событие хранит стек вызовов.
- **Список всех заказов** — команда `jcmd <pid> Thread.dump_to_file -format=json <file>`. Она пишет дамп всех потоков, включая виртуальные, в JSON-файл.
- **Сводка диспетчера** — команда `jcmd <pid> Thread.vthread_scheduler`. Она печатает состояние планировщика виртуальных потоков.

```bash

java -XX:StartFlightRecording:dumponexit=true,filename=recording.jfr -jar app.jar
jfr print --events jdk.VirtualThreadPinned recording.jfr
jcmd <pid> Thread.dump_to_file -format=json threads.json
jcmd <pid> Thread.vthread_scheduler
```

**Разбор команд:**

1. Первая команда запускает приложение с записью JFR и сохраняет запись в `recording.jfr` при завершении JVM.
2. Вторая команда печатает из записи только события закрепления.
3. Третья команда сохраняет дамп всех потоков работающего процесса в `threads.json`.
4. Четвёртая команда показывает, сколько носителей у планировщика и сколько виртуальных потоков ждёт в очереди.

Java SE 27 Core Libraries, раздел «Virtual Threads», описывает событие закрепления:

- Источник: https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html

> The jdk.VirtualThreadPinned event indicates that a virtual thread was pinned (and its carrier thread wasn’t freed) for longer than the threshold duration. This event is enabled by default with a threshold of 20 ms. The event describes what operation is blocking the virtual thread and the reason.

RU:

> Событие jdk.VirtualThreadPinned означает, что виртуальный поток был закреплён (и его носитель не освободился) дольше порогового времени. Событие включено по умолчанию с порогом 20 мс. Оно описывает, какая операция блокирует виртуальный поток, и причину.

JEP 444 объясняет, почему обычный дамп потоков не показывает виртуальные потоки:

- Источник: https://openjdk.org/jeps/444

> Unfortunately the JDK's traditional thread dump, obtained with jstack or jcmd , presents a flat list of threads. This is suitable for dozens or hundreds of platform threads, but is unsuitable for thousands or millions of virtual threads. Accordingly, we will not extend traditional thread dumps to include virtual threads; we will, rather, introduce a new kind of thread dump in jcmd to present virtual threads alongside platform threads, all grouped in a meaningful way.

RU:

> К сожалению, традиционный дамп потоков JDK, который получают через jstack или jcmd, показывает плоский список потоков. Это подходит для десятков или сотен платформенных потоков, но не подходит для тысяч или миллионов виртуальных потоков. Поэтому мы не будем расширять традиционные дампы потоков виртуальными потоками; вместо этого мы введём в jcmd новый вид дампа, который покажет виртуальные потоки рядом с платформенными, сгруппированными осмысленным образом.

**Правило:** закрепление ищут по JFR-событию `jdk.VirtualThreadPinned`, а общую картину смотрят в дампе потоков через `jcmd`.

---

## Вопросы для интервью

1. Сервис на JDK 27 запущен с 8 носителями. В нём 1000 виртуальных потоков одновременно входят каждый в свой `synchronized`-блок и внутри ждут ответа базы данных 200 мс. Простаивают ли носители всё это время? Почему?
2. Склад хранит очередь заказов в `synchronized`-методах, и 200 виртуальных потоков-сборщиков ждут новый заказ в `wait()`. Сервис запущен с 8 носителями. Могут ли остальные виртуальные потоки сервиса работать, пока 200 сборщиков ждут? Почему?
3. Класс `Tariffs` в `static`-блоке загружает тарифы по сети, это занимает 2 секунды. Сразу после старта сервиса 500 виртуальных потоков впервые обращаются к `Tariffs`. Что происходит с носителями в эти 2 секунды и почему JDK не может снять потоки с носителей?
4. Виртуальный поток вызывает через Foreign Function & Memory API нативную функцию, которая блокируется на 5 секунд. Добавит ли планировщик носитель взамен занятого, как он делает при чтении файла? Почему?
5. Касса магазина одна, и возврат через терминал занимает до секунды. Если касса занята дольше 2 секунд, клиенту нужно сразу ответить «касса занята». Что выбрать: `synchronized` или `ReentrantLock`, и какой метод даст такое поведение?
6. Метод под блокировкой записывает строку в общий журнал, а затем отправляет письмо по SMTP, что занимает 300 мс. Все потоки виртуальные, и `synchronized` их не закрепляет. Почему этот код всё равно медленный и как его исправить?
7. Под нагрузкой сервис отвечает медленно, а процессор почти свободен. Есть подозрение, что виртуальные потоки закрепляются на носителях. Какое событие JFR покажет закрепление, с каким порогом оно записывается и какие поля назовут операцию и причину?
8. Нужно увидеть, чем заняты 50 000 виртуальных потоков работающего сервиса. Обычный `jstack` их не показывает. Какой командой получить дамп с виртуальными потоками и в каком формате?

---

**Практика:** [03-locks-pinning-tasks.md](03-locks-pinning-tasks.md)
