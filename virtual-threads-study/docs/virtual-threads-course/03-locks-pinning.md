# Тема 03. Блокировки и закрепление

> **Статус:** теория · **Дальше:** интервью в чате, затем [практика](03-locks-pinning-tasks.md)

Команды `java`, `jfr` и `jcmd` в этой теме запускайте JDK 27. Голый `java` в терминале IntelliJ берёт PATH, а там стоит JDK 17 (`C:\jdk-17\bin\java.exe`). Пишите полный путь:

`"C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java"`
`"C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr"`
`"C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jcmd"`

В `cmd.exe` в папку заходите так: `cd /d D:\...`. Без `/d` приглашение останется `C:\Users\sky>`, и JVM не найдёт файл `.java`. Аргументы `-D...` и `-XX:StartFlightRecording` берите в кавычки.

Для дампа во втором терминале запускайте `PinningInspect.java` из каталога `t03/demos/diagnostics`. Программа спросит `pid` или примет его аргументом: `PinningInspect.java 17908`.

Тема 02 показала выигрыш виртуальных потоков: пока поток ждёт, он делает **unmount**, и **carrier** берёт другую работу. Эта тема разбирает случай, когда ожидание идёт внутри блокировки. Раньше такой поток **carrier** не отпускал. С JDK 24 `synchronized` это больше не делает. Остались редкие случаи **pinning**, и тема показывает, чем они отличаются и как их найти.

---

## Оглавление

- [1. synchronized освобождает carrier](#1-synchronized-освобождает-carrier)
- [2. В каких случаях ещё возможен pinning](#2-в-каких-случаях-ещё-возможен-pinning)
  - [Почему первый оператор плюс закрепляет carrier](#почему-первый-оператор-плюс-закрепляет-carrier)
- [3. synchronized или ReentrantLock](#3-synchronized-или-reentrantlock)
- [4. Как найти закрепление](#4-как-найти-закрепление)
- [Вопросы для интервью](#вопросы-для-интервью)

---

## 1. synchronized освобождает carrier

`Виртуальный поток` при ожидании должен сойти с **carrier**. 
 - Иначе выигрыш в пропускной способности пропадает: **carrier** занят, хотя код ничего не считает.

Раньше это ломалось на `synchronized`. 
 - `Виртуальный поток` захватывал монитор объекта и внутри блока вызывал `sleep`, ждал сеть или `Object.wait()`. 
 - Сойти с **carrier** он не мог. 
  - Такое состояние называется **pinning**.

> **монитор** — блокировка объекта. Её захватывает `synchronized`-метод или `synchronized`-блок. Пока один поток держит монитор, другой в тот же `synchronized` на этом объекте не войдёт.
>
> **pinning** — виртуальный поток заблокирован, но **unmount** сделать нельзя. **carrier** простаивает вместе с ним и не берёт другие виртуальные потоки.

- Также была проблема, когда `виртуальный поток` ещё только ждал чужой монитор: он стоял перед `synchronized` и тоже держал **carrier**.

Если закрепить все **carrier**, остальные виртуальные потоки стоят в очереди планировщика. Поэтому до JDK 24 `synchronized` в коде с виртуальными потоками часто меняли на `ReentrantLock`.

С JDK 24 монитором владеет сам виртуальный поток, а не **carrier**. Поэтому при `sleep`, вводе-выводе и `wait()` внутри `synchronized` поток делает **unmount**. **carrier** берёт другую работу. Когда ожидание кончилось, тот же виртуальный поток садится на любой свободный **carrier** и по-прежнему владеет монитором. Ожидание чужого монитора ведёт себя так же.

Аналогия. 
- Заказ (`виртуальный поток`) ждёт у шлагбаума (`монитор` объекта) склада, пока проедет другой заказ (`задача виртуального потока`, который уже захватил `монитор`). 
- Машина (`поток носитель`) не стоит вместе с `виртуальным потоком` (который ждет `монитор`), а уезжает к следующему заказу (задаче другого `виртуального потока`). 
- Когда шлагбаум (`монитор` объекта) откроется, заказ (задача другого `виртуального потока`)) сядет в любую свободную машину (`поток носитель`).



- Шлагбаум — **монитор** объекта.
- Заказ — `виртуальный поток`.
- Машина — **carrier**.
- Машина уезжает — **unmount**.
- Шлагбаум (**монитор** объекта) помнит заказ (`виртуальный поток`), а не машину (`поток носитель`), так как `монитор` принадлежит `виртуальному потоку`, но не `потоку носителю`.


**Бизнес-пример.** 

**Сервис платежей** хранит баланс счёта в памяти и списывает деньги под `synchronized` на объекте счёта. 

- Общий ресурс — `balance` одного `Account`. 
- Платёж проверяет `balance` **счета клиента**, записывает `операцию списания` по этому счёту в `базу данных` (100 мс) и только после этого уменьшает `balance` в объекте `Account`, в этой критической секции.

- Если два платежа `по одному счёту` пройдут **одновременно**, оба увидят старый баланс и спишут больше, чем есть на счёте. 
  - Поэтому обработка платежа — помещается в `critical section`, для обрабатываемого **счета клиента**, чтобы избежать подобных ситуаций.

Где запускаются виртуальные потоки. Метод `runPayments` отдаёт каждый платёж отдельному виртуальному потоку:

```java
// каждый платёж выполняет свой виртуальный поток
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (Account account : targets) {
        executor.submit(() -> {
            pay(account, PAYMENT_AMOUNT);
            return null;
        });
    }
}
```

Где виртуальный поток ждёт внутри монитора. Метод `pay` держит монитор счёта, пока запись в базу длится 100 мс:

```java
static void pay(Account account, long amount) throws InterruptedException {
    // монитор этого счёта: другой платёж по этому же счёту ждёт здесь
    synchronized (account) {
        if (account.balance < amount) {
            return;
        }

        // запись операции в базу, монитор счёта в это время занят
        Thread.sleep(DB_WRITE_MILLIS);

        account.balance -= amount;
    }
}
```

Весь класс, включая запись **JFR** (`Java Flight Recorder`) и подсчёт событий `jdk.VirtualThreadPinned`, лежит в файле [`AccountMonitorDemo.java`](../../src/main/java/com/example/vtcourse/t03/demos/accountmonitor/AccountMonitorDemo.java).

Запуск JDK 27 с одним **carrier**. Сборка Gradle не нужна: `java` сам компилирует файл.

```bash

cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\accountmonitor
"C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" "-Djdk.virtualThreadScheduler.parallelism=1" AccountMonitorDemo.java
```

Флаг `-Djdk.virtualThreadScheduler.parallelism=1` оставляет один **carrier**. Запись **JFR** (`Java Flight Recorder`) программа включает сама, через класс `jdk.jfr.Recording`, поэтому флаг `-XX:StartFlightRecording` не нужен. Строки для JDK 21 ниже сняты тем же файлом на JDK 21, для сравнения.

```text
JDK 27:  100 платежей по 100 разным счетам: 120 ms
         10 платежей по одному счёту: 1011 ms
         событий jdk.VirtualThreadPinned: 0

JDK 21:  100 платежей по 100 разным счетам: 11027 ms
         10 платежей по одному счёту: 1085 ms
         событий jdk.VirtualThreadPinned: 120
```

**Разбор:**

- **carrier** один. 
  - `Виртуальный поток`, который выполняет платёж, держит `монитор` своего счёта `100 мс`, пока пишет в базу.
  
- `100` платежей по `100` разным счетам: у каждого платежа свой объект `Account` и свой `монитор`.
  - `Виртуальные потоки` не ждут `монитор` друг друга: `виртуальному потоку`, который выполняет платёж со **счёта 1**, `монитор` **счёта 2** `не нужен`.
  
  - На JDK 21 при входе в секцию `synchronized`, `виртуальный поток` закреплялся на **поток-носителе**, когда `виртуальный поток` вошел в критическую секцию и нельзя было сделать `unmount`, пока `виртуальный поток` не выполнит задачу (то есть до выхода из блока `synchronized`), даже если он ждал данные. 
    - Таким образом платежи, выполнялись по очереди и эффективность `виртуальных потоков` сводилась к нулю: например, `100 задач × 100 мс = 10 с`, по замеру `11 с`.
    - **JFR** (`Java Flight Recorder`) — журнал событий JVM. Событие `jdk.VirtualThreadPinned` пишется, когда `виртуальный поток` закрепился на **потоке-носителе** и не смог сделать `unmount`. На JDK 21 таких событий было `120`.
  
  - На JDK 27 при входе в секцию `synchronized` `монитор` берёт `виртуальный поток`, а не **поток-носитель**. Поэтому, когда `виртуальный поток` пишет в базу внутри `critical section`, можно сделать `unmount`, даже если задача ещё не закончена (то есть до выхода из блока `synchronized`).
    - В этом опыте с одним **carrier** работа заняла `120 мс`.
    - `Виртуальный поток`, который выполнял платёж, был **отмонтирован** с **потока-носителя** на время записи в базу. Поэтому все `100` платежей писали в базу одновременно.
    - `120 мс` показывают, что освобождается **поток-носитель**, а не `монитор`. `Виртуальный поток` по-прежнему держит `монитор` своего `счёта`, пока не выйдет из блока `synchronized`.
    - Событий `jdk.VirtualThreadPinned` на JDK 27 было `0`. Значит, ни один `виртуальный поток` не закрепился на **потоке-носителе**, пока ждал запись в базу внутри `synchronized`.


- `10` платежей по одному счёту: все `виртуальные потоки` берут один `монитор` одного объекта `Account`.

  - Пока `виртуальный поток`, который выполняет платёж со **счёта 1**, пишет в базу и держит `монитор`, остальные `9` `виртуальных потоков` ждут перед `synchronized`.
  - Работа заняла около `10 × 100 мс = 1 с` и на JDK 27, и на JDK 21. 
    - Так и должно быть: `critical section` не пускает два списания с одного счёта одновременно.
    
  - Отличие JDK 27 в том, что ждущие `виртуальные потоки` не закрепляются на **поток-носителе**. 
    - Пока они ждут `монитор`, их можно `отмонтировать`, и **поток-носитель** может выполнять другие `виртуальные потоки`, у которых платёж по другому счёту.

![платёж держит монитор счёта во время записи в базу: поток сходит с carrier, а монитор остаётся у него](images/03-synchronized-unmount.png)

**Что показывает рисунок:**

1. Виртуальный **поток A** проводит платёж со счёта 1. Он входит в `synchronized (account)` и становится владельцем **монитора** счёта 1.
2. **Поток A** пишет операцию в базу (`Thread.sleep(100)`) внутри `synchronized` блока. 
  - JDK делает **unmount** `потока A`, 
  - **carrier** `worker-1` освобождается, 
  - а `монитор` счёта 1 остаётся у **потока A**.
3. Планировщик делает **mount** виртуального потока B на `worker-1`. 
  - **Поток B** проводит платёж со счёта 2, поэтому берёт `монитор` счёта 2. `Монитор` счёта 1 ему не нужен.
4. Когда запись в базу закончилась, планировщик делает **mount** потока A на свободный **carrier**. `Поток A` списывает сумму и при выходе из блока отпускает `монитор` счёта 1.

JEP 491 (JDK Enhancement Proposal 491) описывает цель изменения:

- Источник: https://openjdk.org/jeps/491

> Improve the scalability of Java code that uses synchronized methods and statements by arranging for virtual threads that block in such constructs to release their underlying platform threads for use by other virtual threads. This will eliminate nearly all cases of virtual threads being pinned to platform threads, which severely restricts the number of virtual threads available to handle an application's workload.

RU:

> Улучшить масштабируемость Java-кода, использующего synchronized-методы и блоки: виртуальные потоки, заблокированные в таких конструкциях, освобождают свои платформенные потоки для других виртуальных потоков. Это устранит почти все случаи закрепления виртуальных потоков на платформенных, которое сильно ограничивает число виртуальных потоков, доступных для обработки нагрузки приложения.

JEP 491 (JDK Enhancement Proposal 491) отдельно говорит про `Object.wait()`:

- Источник: https://openjdk.org/jeps/491

> The Object.wait() method, and its timed-wait variants, will similarly unmount a virtual thread when waiting and blocking to re-acquire a monitor.

RU:

> Метод Object.wait() и его варианты с таймаутом точно так же размонтируют виртуальный поток, пока тот ждёт и пока блокируется, чтобы снова захватить монитор.

**Правило:** `synchronized` больше не закрепляет виртуальный поток, поэтому переписывать `synchronized` ради виртуальных потоков не нужно.

---

## 2. В каких случаях ещё возможен pinning

`synchronized` больше не держит **carrier**. Оставшийся **pinning** связан не с монитором, а с тем, как JVM делает **unmount**.

У каждого виртуального потока есть свой **call stack** — стек вызовов. Это список кадров. Один **stack frame** — запись одного незавершённого вызова метода: локальные переменные и адрес возврата.

Когда виртуальный поток ждёт (`sleep`, сеть, чужой монитор), JVM копирует его **call stack** с **потока-носителя** в **Java heap**. После этого **поток-носитель** свободен и может выполнить другой виртуальный поток. Это и есть **unmount**.

Скопировать можно только кадры Java-методов. Если на **call stack** лежит **native frame**, копия в **Java heap** невозможна. Тогда виртуальный поток остаётся на **потоке-носителе**. Это оставшийся **pinning**.

**native frame** — кадр вызова функции на C или C++. JVM не знает, как устроен такой кадр, поэтому не может скопировать его в **Java heap** и потом восстановить.

![Call stack из Java-кадров и call stack с native frame](images/03-native-frame-3d.png)

1. Слева все кадры — Java-методы. JVM копирует весь **call stack** в **Java heap** и делает **unmount**, после чего **поток-носитель** свободен.
2. Справа метод `stamp` вызвал C-код, и на вершине стека лежит **native frame**. JVM не может скопировать этот кадр, поэтому виртуальный поток остаётся на `worker-1`.
3. **pinning** длится только пока native-метод не вернул управление. Потом JVM снимает **native frame** со стека, и **unmount** снова возможен.

Что происходит, если `native` вызывает не ваш код, а библиотека, и как это проверить через **JFR** (`Java Flight Recorder`), — в [03-locks-pinning-additional.md](03-locks-pinning-additional.md).

**native frame** разработчик руками на стек не кладёт. Кадр появляется сам, когда код вызывает метод с модификатором `native` через Java Native Interface или внешнюю функцию через Foreign Function and Memory API, либо когда внутри работает сама JVM, например инициализация класса. Java Native Interface — способ вызвать из Java код на C или C++. Foreign Function and Memory API — способ JDK вызвать функцию из `.dll` или `.so` без ручного вызова через Java Native Interface.

Логика программы от **pinning** не ломается. Ломается масштаб: закреплённый **carrier** не берёт другие виртуальные потоки. Если закреплены все **carrier**, очередь виртуальных потоков стоит.

Когда виртуальный поток ждёт, его **carrier** может повести себя одним из трёх способов. Какой из них сработает, зависит от того, где именно поток ждёт.

### Способ 1. Виртуальный поток освобождает carrier

Так происходит, когда виртуальный поток ждёт в Java-коде. Например, он вызывает `Thread.sleep`, читает ответ из сокета или ждёт ответа базы данных через JDBC (Java Database Connectivity).

В этот момент JVM копирует **call stack** виртуального потока в объект **StackChunk**. Этот объект лежит в **Java heap**. После копирования виртуальный поток отпускает **carrier**, то есть делает **unmount**.

Освободившийся **carrier** сразу берёт из очереди другой виртуальный поток. Поэтому планировщику не нужен запасной **carrier**: свободный носитель уже есть.

### Способ 2. JDK просит у планировщика запасной carrier

Так происходит, когда метод JDK надолго занимает поток операционной системы. В `@Service` Spring Boot эти методы почти никогда не вызывают сами. Их вызывает драйвер, клиент HTTP (Hypertext Transfer Protocol) или другая библиотека, пока сервис ждёт снаружи.

Виртуальный поток в таком методе **carrier** не отпускает. Однако перед долгим ожиданием метод JDK сам вызывает внутренний метод `Blocker.begin()`. Этот вызов сообщает `ForkJoinPool` планировщика, что поток операционной системы сейчас будет занят.

Тогда `ForkJoinPool` вызывает `tryCompensate` и запускает запасной **carrier**. Запасной носитель берёт другие виртуальные потоки, пока первый занят. Число носителей при этом не превысит `jdk.virtualThreadScheduler.maxPoolSize`, по умолчанию 256.

Ваш собственный код вызвать `Blocker.begin()` не может, потому что это внутренний класс JDK.

Ниже — ситуации из кода Spring Boot, в которых JDK 27 вызывает `Blocker.begin()`. 

В каждой из них планировщик **добавляет запасной carrier**, если число носителей ещё не достигло 256. 
 - Виртуальный поток при этом **carrier** не отпускает: занятый носитель ждёт, а новую работу берёт уже запасной.

- Сервис ходит во внешнюю систему по имени хоста: 
   - `RestTemplate`, `WebClient`, `Feign`, строка JDBC (Java Database Connectivity) вида `jdbc:postgresql://db.company.local/...`, Redis, Kafka или 
   - отправка письма на сервер SMTP (Simple Mail Transfer Protocol). 
   - Пока операционная система ищет IP-адрес по имени, JDK вызывает `InetAddress.getByName`, `InetAddress.getAllByName` или `getHostName`. 
     - Это самый частый случай способа 2.
     
- Сервис запускает внешнюю программу и ждёт, пока она закончит. 
   - Например, конвертер печатает PDF (Portable Document Format) или `ffmpeg` обрабатывает видео. 
   - JDK вызывает `Process.waitFor()`.

- Сервис читает вывод этой программы или передаёт ей данные на вход. 
  - JDK вызывает `process.getInputStream().read(...)` или `process.getOutputStream().write(...)`.
  
- Два экземпляра сервиса не должны одновременно писать в один файл. 
  - Один экземпляр ждёт, пока другой отпустит файл. 
  - JDK вызывает `FileChannel.lock(...)`.

- Сервис записал файл и должен убедиться, что данные уже на диске, прежде чем ответить клиенту. 
  - JDK вызывает `FileChannel.force(...)`, `FileDescriptor.sync()` или `MappedByteBuffer.force()`. 
  - То же самое, если файл открыт так, что каждая запись сразу ждёт диск: `RandomAccessFile` в режиме `"rws"` или `"rwd"`, либо канал с `StandardOpenOption.SYNC`, `DSYNC` или `ExtendedOpenOption.DIRECT`.
  
- Приложение ждёт ввод с консоли.
  - В веб-сервисе Spring Boot этого нет. JDK вызывает `System.in.read(...)`.

Если ситуации нет в этом списке, JDK `Blocker.begin()` не вызывает, и запасной **carrier** из-за неё не появляется.

На Linux ожидание сети через `Selector.select()` в этот список не входит. Там виртуальный поток отпускает **carrier**, то есть работает способ 1. Способ 2 для `Selector.select()` есть только на Windows: операционная система не даёт снять виртуальный поток с носителя. Сервис, который разворачивают на Linux, этот случай не встречает.

Источник: https://bugs.openjdk.org/browse/JDK-8389671

**Цитата:**

> On Linux and macOS, a blocking selection operation will release the carrier, it's just Windows where we have an OS limitation that doesn't allow this.

**Перевод:**

> На Linux и macOS блокирующая операция выбора отпустит носитель. Только на Windows есть ограничение операционной системы, которое этого не позволяет.

### Способ 3. Виртуальный поток закреплён, и запасного carrier нет

Так происходит при **pinning**. На **call stack** виртуального потока лежит **native frame** или кадр JVM. Например, поток вызвал C-функцию через Foreign Function and Memory API или ждёт внутри `static`-блока.

JVM не может скопировать такой кадр в **StackChunk**. Поэтому **unmount** невозможен, и виртуальный поток остаётся на **carrier**, пока не выйдет из этого кадра.

Запасной **carrier** при этом тоже не появляется. Его запускает только `Blocker.begin()`, а вызов C-функции через Foreign Function and Memory API и `static`-блок этот метод не вызывают. Поэтому их нет в списке способа 2. Для планировщика закреплённый **carrier** выглядит как носитель, который просто выполняет работу. Поэтому планировщик не расширяет `ForkJoinPool`, даже если до предела 256 ещё далеко. Как увидеть, что нового **carrier** нет, в **JFR** (`Java Flight Recorder`) по событию `jdk.ThreadStart` — [дополнение, раздел 4.5](03-locks-pinning-additional.md#45-почему-планировщик-не-добавляет-carrier-при-pinning-и-как-это-увидеть).

### Отдельно: обычное чтение файла

Обычные `FileInputStream.read` и `FileOutputStream.write` не входят в список способа 2 и не делают **unmount**, как в способе 1. Виртуальный поток в них ждёт системного вызова операционной системы, поэтому **carrier** не отпускает. `Blocker.begin()` эти методы тоже не вызывают: JDK 27 считает такое чтение коротким.

Поэтому во время такого чтения **carrier** занят, а запасной носитель не появляется. Обычно это незаметно, потому что чтение с локального диска длится доли миллисекунды.

**pinning** возможен в следующих случаях.

1. Виртуальный поток вызывает `native`-метод или внешнюю функцию и внутри этого вызова блокируется.

   Пример. Сервис ставит штамп на документ PDF (Portable Document Format) через библиотеку на C. Библиотеку здесь имитирует настоящая C-функция сна: `Sleep` из `kernel32` на Windows или `usleep` на Linux. Java вызывает её через Foreign Function and Memory API, поэтому на **call stack** появляется настоящий **native frame**.

   Где запускаются виртуальные потоки. Метод `main` запускает поток `stamp-1`, а через 100 мс поток `health-check`:

   ```java
   try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
       // виртуальный поток stamp-1 вызывает C-код библиотеки печати
       executor.submit(() -> runNamed("stamp-1", () -> pdfStamp.stamp("invoice-1.pdf")));

       Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

       // виртуальный поток health-check показывает, свободен ли carrier
       executor.submit(() -> runNamed("health-check", () -> log("health-check ответил")));
   }
   ```

   Где появляется **native frame**. Метод `stamp` вызывает `sleepInC`, а `sleepInC` вызывает C-функцию сна через Foreign Function and Memory API:

   ```java
   // имитация C-библиотеки печати PDF: штамп ставится 300 мс внутри C-кода
   static class PdfStamp {

       void stamp(String document) {
           log("ставлю штамп на " + document + " в C-коде");

           sleepInC(STAMP_MILLIS);

           log("штамп на " + document + " поставлен");
       }
   }
   ```

   Поиск C-функции `Sleep` или `usleep` и весь класс лежат в файле [`NativeStampPinningDemo.java`](../../src/main/java/com/example/vtcourse/t03/demos/nativestamp/NativeStampPinningDemo.java).

   Запуск JDK 27 с одним **carrier** и записью **JFR** (`Java Flight Recorder`). `parallelism=1` задаёт цель: один носитель. Потолок `maxPoolSize` не трогаем, он остаётся 256. Если планировщик захочет добавить запасной **carrier**, ему есть куда расти. Флаг `--enable-native-access=ALL-UNNAMED` разрешает вызов C-кода без предупреждения.

   ```bash

   cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\nativestamp
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" --enable-native-access=ALL-UNNAMED "-Djdk.virtualThreadScheduler.parallelism=1" "-XX:StartFlightRecording:filename=c1.jfr,jdk.VirtualThreadPinned#threshold=10ms" NativeStampPinningDemo.java
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.VirtualThreadPinned c1.jfr
   ```

   ```text
   440 ms, stamp-1: ставлю штамп на invoice-1.pdf в C-коде
   752 ms, stamp-1: штамп на invoice-1.pdf поставлен
   752 ms, health-check: health-check ответил
   ```

   Вторая команда ничего не печатает: событий `jdk.VirtualThreadPinned` нет.

   - Вызов `sleepInC` — это не Java-байткод. JVM кладёт на **call stack** потока `stamp-1` **native frame**. Пока C-функция спит, виртуальный поток нельзя отмонтировать, и единственный **carrier** простаивает.
   - `health-check` стартовал через 100 мс после штампа, но ответил только на `752 мс`, когда C-функция вернула управление.
   - Событие `jdk.VirtualThreadPinned` JVM пишет, только когда виртуальный поток пытается сделать **park**. Здесь C-код ждёт сам и Java-код не выполняет, поэтому событие не появляется, хотя **carrier** занят все 300 мс.
   - Второй **carrier** не появляется, хотя `maxPoolSize` равен 256. Это способ 3: C-функция не вызывает `Blocker.begin()`, поэтому планировщик замену не запускает.

Случаи 1–4 ниже проверены запуском на JDK 27.0.1.1. В каждом опыте, кроме бизнес-потоков `checkout`, есть виртуальный поток `health-check`. Он стартует через 100 мс и только печатает строку. Если `health-check` отвечает сразу, **carrier** свободен. Если `health-check` ждёт, **carrier** закреплён.

2. Виртуальный поток блокируется внутри инициализатора класса, то есть в блоке `static { … }`.

   Пример. Сервис оформления заказов при первом обращении к классу `Tariffs` качает тарифы по сети. Сеть здесь имитирует `sleep(300)`.

   Где запускаются виртуальные потоки. Метод `main` запускает поток `checkout-1`, а через 100 мс поток `health-check`:

   ```java
   try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
       // виртуальный поток checkout-1 оформляет заказ
       executor.submit(() -> runNamed("checkout-1", TariffInitPinningDemo::checkout));

       Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

       // виртуальный поток health-check показывает, свободен ли carrier
       executor.submit(() -> runNamed("health-check", TariffInitPinningDemo::healthCheck));
   }
   ```

   Где виртуальный поток ждёт внутри `static`-блока. Метод `checkout` впервые читает `Tariffs.RATES`, и JVM выполняет `static`-блок класса `Tariffs` в потоке `checkout-1`:

   ```java
   static class Tariffs {

       static final Map<String, Integer> RATES;

       static {
           log("static-блок Tariffs: качаю тарифы по сети");

           // загрузка тарифов по сети
           sleep(TARIFF_DOWNLOAD_MILLIS);

           RATES = Map.of("standard", 100);

           log("static-блок Tariffs: тарифы загружены");
       }
   }

   static void checkout() {
       // первое обращение к Tariffs: JVM запускает static-блок в этом виртуальном потоке
       int rate = Tariffs.RATES.get("standard");

       log("тариф получен: " + rate);
   }
   ```

   Весь класс лежит в файле [`TariffInitPinningDemo.java`](../../src/main/java/com/example/vtcourse/t03/demos/tariffinit/TariffInitPinningDemo.java).

   Запуск JDK 27 с одним **carrier** и записью **JFR** (`Java Flight Recorder`). Метод `Executors.newVirtualThreadPerTaskExecutor()` есть с Java 21, поэтому голый `java` из PATH (JDK 17) этот файл не скомпилирует.

   ```bash

   cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\tariffinit
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" "-Djdk.virtualThreadScheduler.parallelism=1" "-XX:StartFlightRecording:filename=c2.jfr,jdk.VirtualThreadPinned#threshold=10ms" TariffInitPinningDemo.java
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.VirtualThreadPinned c2.jfr
   ```

   ```text
   8 ms, checkout-1: static-блок Tariffs: качаю тарифы по сети
   312 ms, checkout-1: static-блок Tariffs: тарифы загружены
   312 ms, checkout-1: тариф получен: 100
   313 ms, health-check: health-check ответил

   jdk.VirtualThreadPinned {
     duration = 300 ms
     blockingOperation = "LockSupport.park"
     pinnedReason = "VM call to com.example.vtcourse.t03.demos.tariffinit.TariffInitPinningDemo$Tariffs.<clinit> on stack"
     carrierThread = "ForkJoinPool-1-worker-1"
   }
   ```

   - JVM выполняет `static`-блок как часть своей работы, в методе `<clinit>`. Поэтому на **call stack** виртуального потока `checkout-1` лежит кадр JVM.
   - Пока `checkout-1` ждёт сеть внутри `static`-блока, JVM не может сделать `unmount`. `checkout-1` держит единственный **carrier** `300 мс`.
   - `health-check` стартовал на `100 мс`, пока `static`-блок ещё спал. Однако `health-check` ответил только на `313 мс`, после конца `static`-блока.

3. Виртуальный поток ждёт, пока другой `виртуальный поток` закончит инициализацию того же класса.

  
 **Пример**. 
 
Три запроса `checkout` почти одновременно впервые обращаются к `Tariffs`. 
 - `static`-блок выполняет только один `виртуальный поток`. 
 - Два других ждут, пока инициализация закончится.

   Здесь важно, как код обращается к классу. В JDK 26 это ожидание переделали: если код читает поле `Tariffs.RATES`, вызывает `static`-метод или делает `new`, ждущий `виртуальный поток` делает `unmount`. Если код инициализирует класс через `Class.forName`, ждущий `виртуальный поток` по-прежнему закрепляет **carrier**.

   `Class.forName` в бизнес-коде встречается, когда имя класса берут из конфигурации: старая загрузка драйвера JDBC (Java Database Connectivity) `Class.forName("org.postgresql.Driver")` или плагин, имя которого записано в `application.yml`.

   Где запускаются виртуальные потоки. Метод `main` запускает три потока `checkout`, а через 100 мс поток `health-check`:

   ```java
   try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
       // три виртуальных потока checkout почти одновременно впервые обращаются к Tariffs
       for (int index = 1; index <= CHECKOUT_REQUESTS; index++) {
           String name = "checkout-" + index;

           executor.submit(() -> runNamed(name, () -> {
               try {
                   checkout();
               } catch (ClassNotFoundException e) {
                   throw new IllegalStateException(e);
               }
           }));
       }

       Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

       // виртуальный поток health-check показывает, свободен ли второй carrier
       executor.submit(() -> runNamed("health-check", TariffWaitPinningDemo::healthCheck));
   }
   ```

   Где виден выбор между двумя вариантами. Класс `Tariffs` тот же, что в случае 2: `static`-блок качает тарифы 300 мс. Метод `checkout` обращается к `Tariffs` одним из двух способов:

   ```java
   static void checkout() throws ClassNotFoundException {
       if (byName) {
           // вариант 2: класс по имени из конфигурации
           Class.forName(Tariffs.class.getName());
       } else {
           // вариант 1: обычное чтение поля
           int rate = Tariffs.RATES.get("standard");
       }

       log("тарифы готовы");
   }
   ```

   Весь класс лежит в файле [`TariffWaitPinningDemo.java`](../../src/main/java/com/example/vtcourse/t03/demos/tariffwait/TariffWaitPinningDemo.java).

   Аргумент `forName` в командной строке включает вариант 2: метод `main` ставит `byName = true`.

   Запуск с двумя **carrier**. Первый **carrier** занят виртуальным потоком, который выполняет `static`-блок, как в случае 2. По второму **carrier** видно, держат ли его ждущие виртуальные потоки.

   Вариант 1, обычное чтение поля:

   ```bash

   cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\tariffwait
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" "-Djdk.virtualThreadScheduler.parallelism=2" "-XX:StartFlightRecording:filename=c3.jfr,jdk.VirtualThreadPinned#threshold=10ms" TariffWaitPinningDemo.java
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.VirtualThreadPinned c3.jfr
   ```

   ```text
   46 ms, checkout-1: static-блок Tariffs: качаю тарифы по сети
   132 ms, health-check: health-check ответил
   384 ms, checkout-1: static-блок Tariffs: тарифы загружены
   385 ms, checkout-2: тарифы готовы
   385 ms, checkout-3: тарифы готовы
   386 ms, checkout-1: тарифы готовы

   jdk.VirtualThreadPinned {
     duration = 307 ms
     blockingOperation = "LockSupport.park"
     pinnedReason = "VM call to com.example.vtcourse.t03.demos.tariffwait.TariffWaitPinningDemo$Tariffs.<clinit> on stack"
     carrierThread = "ForkJoinPool-1-worker-1" (javaThreadId = 40)
     eventThread = "checkout-1" (javaThreadId = 39, virtual)
     ...
   }
   ```

   Вариант 2, `Class.forName`. Команда та же, в конце добавлен аргумент `forName`:

   ```bash

   cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\tariffwait
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" "-Djdk.virtualThreadScheduler.parallelism=2" "-XX:StartFlightRecording:filename=c3-forname.jfr,jdk.VirtualThreadPinned#threshold=10ms" TariffWaitPinningDemo.java forName
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.VirtualThreadPinned c3-forname.jfr
   ```

   ```text
   14 ms, checkout-1: static-блок Tariffs: качаю тарифы по сети
   318 ms, checkout-1: static-блок Tariffs: тарифы загружены
   319 ms, checkout-2: тарифы готовы
   319 ms, checkout-1: тарифы готовы
   319 ms, checkout-3: тарифы готовы
   320 ms, health-check: health-check ответил

   jdk.VirtualThreadPinned {
     duration = 300 ms
     blockingOperation = "LockSupport.park"
     pinnedReason = "VM call to com.example.vtcourse.t03.demos.tariffwait.TariffWaitPinningDemo$Tariffs.<clinit> on stack"
     carrierThread = "ForkJoinPool-1-worker-1" (javaThreadId = 40)
     eventThread = (javaThreadId = 39, virtual)
     ...
   }

   jdk.VirtualThreadPinned {
     duration = 305 ms
     blockingOperation = "Object.wait"
     pinnedReason = "Waited for initialization of com.example.vtcourse.t03.demos.tariffwait.TariffWaitPinningDemo$Tariffs by another thread"
     carrierThread = "ForkJoinPool-1-worker-2" (javaThreadId = 43)
     eventThread = (javaThreadId = 41, virtual)
     stackTrace = [
       java.lang.Class.forName0(String, boolean, ClassLoader)
       java.lang.Class.forName(String, Class) line: 479
       java.lang.Class.forName(String) line: 469
       com.example.vtcourse.t03.demos.tariffwait.TariffWaitPinningDemo.checkout() line: 38
       com.example.vtcourse.t03.demos.tariffwait.TariffWaitPinningDemo.lambda$main$1() line: 61
       ...
     ]
   }
   ```

   Какой из трёх потоков `checkout` первым войдёт в `static`-блок, решает планировщик, поэтому от запуска к запуску это `checkout-1` или `checkout-2`. Поле `eventThread` иногда пустое: **JFR** (`Java Flight Recorder`) запомнил виртуальный поток до того, как `runNamed` дал ему имя. Поэтому поток узнают по `javaThreadId` и по стеку, а миллисекунды в вашем запуске будут немного другими.

   - В обоих вариантах первое событие — **pinning** потока, который выполняет `static`-блок, как в случае 2. Этот поток держит первый **carrier** `worker-1`.
   - В варианте 1 `health-check` ответил на `132 мс`, ещё до конца `static`-блока. Ждущие виртуальные потоки сделали `unmount` и не заняли второй **carrier**. Второго события нет.
   - В варианте 2 `health-check` ответил только на `320 мс`. Второе событие показывает, что ждущий виртуальный поток держал второй **carrier** `worker-2` `305 мс`. В его стеке `Class.forName0` — **native frame**, который вызвал метод `checkout()` в варианте 2.

4. Виртуальный поток блокируется, пока **ClassLoader** загружает класс при первом обращении к нему.

   **ClassLoader** — объект, который находит файл `.class` и передаёт его байты в JVM. Обычно он читает класс с локального диска за доли миллисекунды. Медленно бывает, когда классы плагина лежат в удалённом JAR (Java Archive).

   Пример. Сервис подключает правило скидки как плагин из удалённого JAR (Java Archive). Класс `Checkout` при первом вызове делает `new DiscountRule()`. JVM просит **ClassLoader** плагина найти `DiscountRule`, и **ClassLoader** качает класс по сети. Сеть здесь имитирует `sleep(300)`.

   Чтобы пример был одним файлом, классы плагина `Checkout` и `DiscountRule` вложены в `PluginLoadPinningDemo`. Байты их `.class` **ClassLoader** плагина берёт у родительского **ClassLoader**. Для JVM это всё равно классы плагина: их определяет `RemoteJarClassLoader`.

   Где запускаются виртуальные потоки. Метод `main` загружает класс `Checkout` через **ClassLoader** плагина и запускает поток `checkout-1`, а через 100 мс поток `health-check`:

   ```java
   ClassLoader loader = new RemoteJarClassLoader(PluginLoadPinningDemo.class.getClassLoader());

   // Checkout загружает ClassLoader плагина, поэтому и DiscountRule JVM попросит у него
   Runnable checkout = (Runnable) loader
           .loadClass(CHECKOUT_CLASS)
           .getDeclaredConstructor()
           .newInstance();

   try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
       // виртуальный поток checkout-1 считает скидку через плагин
       executor.submit(() -> runNamed("checkout-1", checkout));

       Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

       // виртуальный поток health-check показывает, свободен ли carrier
       executor.submit(() -> runNamed("health-check", () -> log("health-check ответил")));
   }
   ```

   Где виртуальный поток ждёт, пока **ClassLoader** загрузит класс. Метод `run` класса `Checkout` делает `new DiscountRule()`, и JVM вызывает `loadClass` у **ClassLoader** плагина в потоке `checkout-1`:

   ```java
   @Override
   public void run() {
       // первое обращение к DiscountRule: JVM вызывает loadClass в этом виртуальном потоке
       int percent = new DiscountRule().percent();

       log("скидка " + percent + "%");
   }
   ```

   Внутри `loadClass` класса `RemoteJarClassLoader` скачивание класса по сети имитирует `sleep`:

   ```java
   if (name.equals(DISCOUNT_RULE_CLASS)) {
       log("ClassLoader: качаю DiscountRule из удалённого JAR");

       // скачивание класса по сети
       sleep(REMOTE_JAR_MILLIS);
   }
   ```

   Весь класс, включая `RemoteJarClassLoader` целиком, лежит в файле [`PluginLoadPinningDemo.java`](../../src/main/java/com/example/vtcourse/t03/demos/pluginload/PluginLoadPinningDemo.java).

   Запуск JDK 27 с одним **carrier** и записью **JFR** (`Java Flight Recorder`). Сборка Gradle не нужна.

   ```bash

   cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\pluginload
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" "-Djdk.virtualThreadScheduler.parallelism=1" "-XX:StartFlightRecording:filename=c4.jfr,jdk.VirtualThreadPinned#threshold=10ms" PluginLoadPinningDemo.java
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.VirtualThreadPinned --stack-depth 12 c4.jfr
   ```

   ```text
   15 ms, checkout-1: ClassLoader: качаю DiscountRule из удалённого JAR
   320 ms, checkout-1: скидка 10%
   321 ms, health-check: health-check ответил

   jdk.VirtualThreadPinned {
     duration = 298 ms
     pinnedReason = "Freeze or preempt failed (2)"
     stackTrace = [
       ...
       java.lang.Thread.sleep(long) line: 593
       com.example.vtcourse.t03.demos.pluginload.PluginLoadPinningDemo.sleep(long) line: 123
       com.example.vtcourse.t03.demos.pluginload.PluginLoadPinningDemo$RemoteJarClassLoader.loadClass(String, boolean) line: 64
       java.lang.ClassLoader.loadClass(String) line: 502
       com.example.vtcourse.t03.demos.pluginload.PluginLoadPinningDemo$Checkout.run() line: 34
       ...
     ]
   }
   ```

   - Метод `loadClass` вызывает сама JVM, когда встречает `new DiscountRule()`. В стеке события это видно: под `RemoteJarClassLoader.loadClass` сразу лежит `Checkout.run`, а вызова `loadClass` в коде `run` нет. Между ними — кадр JVM.
   - Пока `loadClass` ждёт сеть, JVM не может сделать `unmount`. `checkout-1` держит **carrier** `298 мс`, и `health-check` ждёт до `321 мс`.

5. Виртуальный поток первый раз склеивает строки оператором `+`. Почему фабрика склейки даёт кадр native / кадр стека JVM и как это снимает `StringBuilder` — в [подтеме ниже](#почему-первый-оператор-плюс-закрепляет-carrier).

### Почему первый оператор плюс закрепляет carrier

`StringConcatFactory.makeConcatWithConstants` — обычный Java-метод JDK, класс `java.lang.invoke.StringConcatFactory`. Сам по себе он не кадр native и не кадр стека JVM. Кадр native / кадр стека JVM появляется внутри первого вызова, когда JVM создаёт новый класс для этой склейки.

Компилятор не склеивает `iban + ": -" + amount` в байткод `append`. Он ставит вызов фабрики. Первый раз, когда виртуальный поток доходит до этой строки, готового кода склейки ещё нет. Фабрика вызывает `InlineHiddenClassStrategy.generate`.

`InlineHiddenClassStrategy` — вложенный класс той же фабрики в JDK, не класс приложения. Метод `generate` на лету собирает крошечный класс только для этого шаблона склейки: IBAN, литерал `": -"`, сумма. У этого класса нет файла `.java` в проекте и нет имени в пакете приложения. Такие классы JVM называет скрытыми. Потом фабрика кладёт скрытый класс в свою внутреннюю `ConcurrentHashMap`. Это не `byIban` из `PaymentLedger`.

Сборка скрытого класса идёт через `defineClass`: JVM регистрирует новый класс. Этот участок — native-код и кадры самой виртуальной машины. Их JVM не умеет скопировать в **Java heap**.

**unmount** копирует **call stack** виртуального потока с **carrier** в кучу, чтобы **carrier** взял другую работу. Скопировать можно только кадры Java-методов. Пока на стеке лежит кадр native или кадр стека JVM, копия невозможна. Поток остаётся на **carrier**. Это и есть **pinning**.

Так падал `T03PayTest.manyAccounts` на строке `records.add(iban + ": -" + amount)` в `PaymentLedger.record`. Двести виртуальных потоков впервые дошли до этой склейки сразу. Поток `pay-11` в этот момент ждал монитор таблицы фабрики: `blockingOperation = "Contended monitor enter"`, вершина стека — `ConcurrentHashMap.putVal`. Ждать монитор виртуальный поток обычно может с **unmount**. Здесь ниже по стеку ещё шла генерация скрытого класса, поэтому сойти с **carrier** было нельзя. **JFR** пишет `pinnedReason = "Native or VM frame on stack"`. Длилось это доли миллисекунды, не запись в базу на 100 мс.

Стек в тот момент:

```text

pay-11 (virtual)
  T03PaymentService.pay
    PaymentLedger.record
      makeConcatWithConstants
        generate
          defineClass
          putVal ждёт монитор
```

`pay-11` — виртуальный поток платежа. `record` — ваша строка с `+`. `makeConcatWithConstants` и `generate` — Java-методы JDK. `defineClass` — native / кадр JVM, его нельзя скопировать. `putVal` — место, где поток хотел сделать **unmount** и не смог.

Второй и следующие вызовы той же склейки скрытый класс уже не собирают: фабрика вызывает готовый код. Поэтому на прогретой JVM этого **pinning** может не быть.

Решение — не `+`, а `StringBuilder.append`. Это обычные Java-методы. Фабрика, `generate` и `defineClass` не вызываются. На стеке только Java-кадры, **unmount** при ожидании снова возможен. `StringBuffer` не нужен: буфер локальный, чужие потоки его не делят.

Разбор полей того же события **JFR** — в [03-locks-pinning-errors.md](03-locks-pinning-errors.md).

В обычном приложении на Spring Boot эти случаи почти не встречаются. Контроллер, `@Service` и драйвер JDBC (Java Database Connectivity) PostgreSQL работают на Java-байткоде, без `native`-методов. Spring создаёт **bean** в `ApplicationContext`, а не качает данные в `static { … }`. Классы приложения лежат в локальном JAR (Java Archive), и **ClassLoader** читает их быстро.

**pinning** появляется в таких ситуациях: в `static`-блоке есть сеть или диск, класс инициализируют через `Class.forName`, плагин грузят из удалённого JAR (Java Archive), подключена библиотека с `native`-методами, например печать PDF (Portable Document Format), либо виртуальный поток первый раз склеивает строки через `+`.

Аналогия.

- Заказ (`виртуальный поток`) едет в машине (`поток-носитель`). Чтобы машина уехала к другому заказу, заказ нужно высадить: скопировать его бумаги (**call stack**) в архив на складе (**Java heap**). Это **unmount**.
- Если водитель чинит что-то внутри машины (**native frame** или кадр JVM), бумаги заказа скопировать нельзя. Машина стоит, пока ремонт не кончится. Это **pinning**.
- Пока машина стоит, другой заказ (`другой виртуальный поток`) свободную машину не получает.

- Заказ — `виртуальный поток`.
- Машина — **carrier**.
- Бумаги заказа — **call stack**.
- Архив на складе — **Java heap**.
- Машина уезжает — **unmount**.
- Ремонт внутри машины — **native frame** или кадр JVM.
- Машина стоит — **pinning**.

![Блокировка в static-блоке закрепляет поток на carrier](images/03-pinned.png)

**Что показывает рисунок:**

1. Планировщик делает **mount** виртуального потока A на `worker-1`.
2. Поток A впервые обращается к классу `Tariffs`, и JVM выполняет `static`-блок этого класса. Внутри `static`-блока поток A блокируется.
3. На **call stack** потока A лежит кадр JVM. JVM не может скопировать этот стек в **Java heap**, поэтому A не может сойти с **carrier**. **carrier** `worker-1` простаивает вместе с A.
4. Виртуальный поток B готов работать, но ждёт свободный **carrier**. Планировщик делает **mount** потока B только после того, как `static`-блок закончился.

JEP 491 (JDK Enhancement Proposal 491) перечисляет оставшиеся случаи закрепления:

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

JEP 491 (JDK Enhancement Proposal 491) вышел в JDK 24. В JDK 26 ожидание чужой инициализации класса переделали, поэтому третий пункт цитаты на JDK 27 действует только для пути через `Class.forName` и других нативных вызовов:

- Источник: https://www.oracle.com/java/technologies/javase/26-relnote-issues.html

> Virtual Threads Now Unmount from Carrier When Waiting for Another Thread to Execute a Class Initializer (JDK-8369238)
>
> A virtual thread that tries to initialize a class already being initialized by another thread will now, in most cases, be unmounted from its carrier while waiting. Previously, the behavior was to pin the virtual thread to its carrier while waiting for the other thread to execute the class initializer.

RU:

> Виртуальные потоки теперь размонтируются с носителя, когда ждут, пока другой поток выполнит инициализатор класса (JDK-8369238)
>
> Виртуальный поток, который пытается инициализировать класс, уже инициализируемый другим потоком, теперь в большинстве случаев размонтируется с носителя на время ожидания. Раньше виртуальный поток на время ожидания закреплялся на носителе, пока другой поток выполнял инициализатор класса.

Описание изменения называет, какие пути пока не переделаны:

- Источник: https://bugs.openjdk.org/browse/JDK-8369238

> … we can reuse the same mechanism to preempt all virtual threads blocked waiting for a class to be initialized along some of the most common initialization paths, in particular, when executing invokestatic, new, getstatic and putstatic from the interpreter.

RU:

> … можно использовать тот же механизм, чтобы вытеснять все виртуальные потоки, заблокированные в ожидании инициализации класса, на самых частых путях инициализации, а именно при выполнении из интерпретатора `invokestatic`, `new`, `getstatic` и `putstatic`.

`getstatic` — чтение `static`-поля, например `Tariffs.RATES`. `invokestatic` — вызов `static`-метода. `Class.forName` в этот список не входит.

Java SE 27 Core Libraries, раздел «Virtual Threads», называет native-методы и внешние функции:

- Источник: https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html

> A virtual thread cannot be unmounted during blocking operations when it is pinned to its carrier. A virtual thread is pinned when it runs a native method or a foreign function (see Foreign Function and Memory API). Pinning does not make an application incorrect, but it might hinder its scalability.

RU:

> Виртуальный поток нельзя размонтировать во время блокирующих операций, если он закреплён на носителе. Виртуальный поток закреплён, когда выполняет native-метод или внешнюю функцию (см. Foreign Function and Memory API). Закрепление не делает приложение некорректным, но может мешать его масштабируемости.

JEP 444 (JDK Enhancement Proposal 444) говорит, что планировщик не компенсирует закрепление:

- Источник: https://openjdk.org/jeps/444

> The scheduler does not compensate for pinning by expanding its parallelism.

RU:

> Планировщик не компенсирует закрепление увеличением своего параллелизма.

**Правило.**

На JDK 27 `виртуальный поток` закрепляется на **потоке-носителе**, если ждёт, пока на его **call stack** лежит **native frame** или кадр JVM.

  - Так бывает в пяти ситуациях: `native`-вызов, ожидание сети или диска внутри `static`-блока, ожидание чужой инициализации класса через `Class.forName`, медленная загрузка класса через **ClassLoader** и первый оператор `+` у строк, пока фабрика склейки генерирует скрытый класс.

Поэтому в `static`-блоке не ходят в сеть и не читают файлы.

  - Тарифы и другие данные загружают в **bean** при старте приложения, а не в `static { … }` при первом обращении к классу.

---

## 3. synchronized или ReentrantLock

После JEP 491 (JDK Enhancement Proposal 491) виртуальные потоки на выбор блокировки не влияют. `synchronized` **carrier** больше не держит. Значит, `ReentrantLock` берут не «чтобы не было pinning», а только если нужен таймаут, прерывание ожидания или честная очередь.

`synchronized` короче. Монитор освобождается сам при выходе из блока, даже если блок бросил **exception**.

`ReentrantLock` даёт то, чего у монитора нет:

- `tryLock(timeout)` ждёт блокировку не дольше заданного времени и возвращает `false`, если не дождался;
- `lockInterruptibly()` позволяет прервать ожидание блокировки через `interrupt()`;
- `new ReentrantLock(true)` пропускает потоки в порядке очереди.

Блокировку держат как можно меньше. Если виртуальный поток выполняет ввод-вывод под блокировкой, остальные виртуальные потоки выстраиваются в очередь у этой блокировки, а не у **carrier**.

**Бизнес-пример.** В магазине одна фискальная касса на возвраты. Два клиента почти одновременно нажимают «оформить возврат» в приложении. Каждый запрос HTTP (Hypertext Transfer Protocol) в Spring Boot с виртуальными потоками — отдельный виртуальный поток. Оба вызывают один метод `refund` одного объекта кассы. Терминал кассы занят 3 секунды.

С `synchronized` второй виртуальный поток ждал бы все 3 секунды у монитора. Запрос HTTP клиента висел бы, пока касса не закончит чужой возврат.

С `ReentrantLock.tryLock(2, SECONDS)` второй виртуальный поток ждёт не дольше 2 секунд. Если кассу не отдали, метод возвращает «касса занята», и клиент сразу видит ответ.

Где запускаются виртуальные потоки. Метод `main` запускает возврат `order-1`, а через 50 мс возврат `order-2`. Каждый возврат — отдельный виртуальный поток, как отдельный запрос HTTP (Hypertext Transfer Protocol):

```java
// каждый HTTP-запрос на возврат — свой виртуальный поток
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    executor.submit(() -> printRefund("order-1"));

    Thread.sleep(SECOND_CLIENT_DELAY_MILLIS);

    executor.submit(() -> printRefund("order-2"));
}
```

Где виртуальный поток ждёт кассу не дольше 2 секунд. Метод `refund` вызывает `tryLock` с таймаутом на одном объекте `ReentrantLock`:

```java
// одна касса на весь магазин
static final ReentrantLock cashbox = new ReentrantLock();

static String refund(String orderId) throws InterruptedException {
    // ждать кассу не дольше 2 секунд
    if (!cashbox.tryLock(CASHBOX_WAIT_SECONDS, TimeUnit.SECONDS)) {
        return orderId + ": касса занята, возврат поставлен в очередь";
    }

    try {
        // терминал кассы проводит возврат
        Thread.sleep(TERMINAL_MILLIS);

        return orderId + ": возврат выполнен";
    } finally {
        cashbox.unlock();
    }
}
```

Весь класс лежит в файле [`RefundDeskDemo.java`](../../src/main/java/com/example/vtcourse/t03/demos/refunddesk/RefundDeskDemo.java).

Запуск JDK 27. Сборка Gradle и `--enable-preview` не нужны.

```bash

cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\refunddesk
"C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" RefundDeskDemo.java
```

```text
order-2: касса занята, возврат поставлен в очередь
order-1: возврат выполнен
```

**Разбор:**

- `cashbox` — один объект `ReentrantLock` на всю кассу. Оба виртуальных потока вызывают `tryLock` на нём.
- Виртуальный поток заказа `order-1` входит первым. `tryLock` возвращает `true`. Поток держит блокировку 3 секунды, пока имитирует терминал.
- Через 50 мс стартует виртуальный поток заказа `order-2`. Он тоже вызывает `tryLock` на том же `cashbox`. Блокировка занята, поэтому поток ждёт.
- Через 2 секунды `tryLock` возвращает `false`. Поток `order-2` не входит в `try`/`finally` и сразу возвращает «касса занята». Поэтому эта строка в логе появляется раньше.
- Через 3 секунды поток `order-1` выходит из `try` и в `finally` вызывает `unlock()`. Без `finally` блокировка осталась бы занятой, если бы терминал бросил **exception**.
- Если бы вместо `tryLock` стоял `synchronized (cashbox)`, поток `order-2` ждал бы все 3 секунды и тоже напечатал бы «возврат выполнен». Таймаута у монитора нет.

Аналогия.

- Касса (`ReentrantLock cashbox`) — шлагбаум с табло: ждать можно не дольше 2 секунд.
- Заказ `order-1` (`виртуальный поток`) подъехал первым, шлагбаум его пропустил, терминал работает 3 секунды.
- Заказ `order-2` (`другой виртуальный поток`) подъехал к тому же шлагбауму. 2 секунды табло тикает, шлагбаум не открылся. Заказ едет в объезд: «касса занята».
- Простой шлагбаум без табло — `synchronized`: второй заказ стоял бы, пока первый не уедет.

JEP 491 (JDK Enhancement Proposal 491) говорит, как выбирать:

- Источник: https://openjdk.org/jeps/491

> Once the synchronized keyword no longer pins virtual threads, you can choose between synchronized and the APIs in the java.util.concurrent.locks package based solely upon which best solves the problem at hand.
>
> …
>
> Use synchronized where practical, since it is more convenient and less error prone, and use ReentrantLock and the other APIs in java.util.concurrent.locks when more flexibility is required. Either way, reduce the potential for contention by narrowing the scope of locks and avoid, where possible, doing I/O or other blocking operations while holding locks.

RU:

> Раз ключевое слово synchronized больше не закрепляет виртуальные потоки, выбирать между synchronized и программным интерфейсом пакета java.util.concurrent.locks можно только по тому, что лучше решает задачу.
>
> …
>
> Используйте synchronized, где это практично, потому что так удобнее и меньше ошибок, а ReentrantLock и другие программные интерфейсы java.util.concurrent.locks — когда нужна бо́льшая гибкость. В любом случае уменьшайте вероятность конкуренции, сужая область блокировок, и по возможности избегайте ввода-вывода и других блокирующих операций под блокировкой.

**Правило:** по умолчанию берут `synchronized`; `ReentrantLock` берут, когда нужны таймаут, прерывание ожидания или честная очередь.

---

## 4. Как найти закрепление

Оставшийся **pinning** в работающем сервисе сам себя не показывает. Его находят тремя инструментами.

### Инструменты

| Что нужно узнать | Инструмент |
|---|---|
| Какой виртуальный поток закрепился, на какой операции и почему | событие **JFR** (`Java Flight Recorder`) `jdk.VirtualThreadPinned` |
| Чем сейчас заняты все потоки, включая виртуальные | `jcmd <pid> Thread.dump_to_file -format=json <file>` |
| Сколько **carrier** у планировщика и сколько задач ждёт в очереди | `jcmd <pid> Thread.vthread_scheduler` |

Обычный `jstack` виртуальные потоки не показывает.

### Событие jdk.VirtualThreadPinned

1. **Название события** — `jdk.VirtualThreadPinned`.
2. **Когда JVM его пишет.** Виртуальный поток хотел подождать и отпустить **carrier**, но не смог из-за **pinning**.
3. **Порог — 20 мс по умолчанию.** JVM пишет событие, только если закрепление длилось дольше 20 мс. Закрепление на 5 мс в журнал не попадает.
4. **Порог меняют флагом запуска.** Например, `jdk.VirtualThreadPinned#threshold=10ms` внутри `-XX:StartFlightRecording` записывает закрепления дольше 10 мс.
5. **Событие включено по умолчанию.** Его пишет любая запись **JFR**, отдельно включать не нужно.

Поля события:

| Поле | Что показывает | Пример |
|---|---|---|
| `duration` | сколько виртуальный поток держал **carrier** закреплённым | `30,0 s` |
| `blockingOperation` | на какой операции поток ждал | `LockSupport.park`: внутри был `Thread.sleep` |
| `pinnedReason` | почему поток нельзя было снять с **carrier** | `VM call to Tariffs.<clinit> on stack`: на стеке `static`-блок |
| `carrierThread` | какой **carrier** был занят | `ForkJoinPool-1-worker-1` |
| `eventThread` | какой виртуальный поток закрепился | `tariffs-loader` или пустая строка, если имя дали позже |
| `stackTrace` | стек вызовов в момент закрепления | `park` → `sleep` → `Tariffs.<clinit>` → `loadTariffs` |

`duration` — это поле события, а не его название и не порог. Порог решает, попадёт ли событие в журнал. `duration` показывает, сколько закрепление длилось на самом деле.

Аналогия. У диспетчера есть журнал. Если машина простояла с заказом дольше 20 мс, диспетчер записывает, где и почему. Ещё у диспетчера есть сводка: сколько машин работает и сколько заказов ждёт.

- Журнал простоев — событие **JFR** (`Java Flight Recorder`) `jdk.VirtualThreadPinned`.
- Список всех заказов — дамп через `jcmd Thread.dump_to_file`.
- Сводка диспетчера — `jcmd Thread.vthread_scheduler`.

**Пример.** `jcmd` подключается только к работающей JVM, поэтому программе нужно прожить достаточно долго. `PinningDiagnosticsDemo` — сервис заказов, который работает 60 секунд:

- 1000 виртуальных потоков `order-1` … `order-1000` ждут платёжный шлюз 60 секунд. Они сделали **unmount** и **carrier** не держат.
- Виртуальный поток `tariffs-loader` впервые обращается к `Tariffs`, и `static`-блок качает тарифы 30 секунд. Этот поток закрепляет единственный **carrier**.
- Виртуальный поток `health-check` стоит в очереди планировщика: свободного **carrier** для него нет.

Где запускаются виртуальные потоки. Метод `main` запускает 1000 потоков заказов, затем поток `tariffs-loader`, затем поток `health-check`:

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    // 1000 виртуальных потоков заказов ждут платёжный шлюз 60 секунд
    for (int index = 1; index <= ORDER_REQUESTS; index++) {
        String name = "order-" + index;

        executor.submit(() -> runNamed(name, PinningDiagnosticsDemo::waitPayment));
    }

    Thread.sleep(ORDERS_PARK_DELAY_MILLIS);

    // виртуальный поток tariffs-loader закрепляет carrier
    executor.submit(() -> runNamed("tariffs-loader", PinningDiagnosticsDemo::loadTariffs));

    Thread.sleep(HEALTH_CHECK_DELAY_MILLIS);

    // виртуальный поток health-check ждёт свободный carrier в очереди планировщика
    executor.submit(() -> runNamed("health-check", () -> log("health-check ответил")));

    log("во втором терминале запустите PinningInspect.java и вставьте этот pid");
}
```

Где один поток делает **unmount**, а другой закрепляет **carrier**. Метод `waitPayment` просто спит, а метод `loadTariffs` впервые обращается к `Tariffs`, и `static`-блок качает тарифы 30 секунд:

```java
static void waitPayment() {
    // ожидание ответа платёжного шлюза: виртуальный поток делает unmount
    sleep(PAYMENT_WAIT_MILLIS);
}

static void loadTariffs() {
    // первое обращение к Tariffs: static-блок закрепляет единственный carrier на 30 секунд
    int rate = Tariffs.RATES.get("standard");

    log("тариф получен: " + rate);
}
```

Класс `Tariffs` устроен так же, как в случае 2, только `static`-блок спит 30 секунд. Весь класс лежит в файле [`PinningDiagnosticsDemo.java`](../../src/main/java/com/example/vtcourse/t03/demos/diagnostics/PinningDiagnosticsDemo.java).

`PinningInspect` — вспомогательная программа для второго терминала. Она спрашивает `pid` в консоли или читает его из аргумента командной строки. Затем она по очереди запускает `jcmd` и `jfr` того же JDK 27 и печатает пояснения к полям вывода.

Где программа снимает диагностику. Метод `main` вызывает три команды:

```java
// сводка планировщика: сколько carrier и сколько задач в очереди
run(List.of(JCMD_BIN, pid, "Thread.vthread_scheduler"));

// дамп всех потоков, включая виртуальные, в файл threads.json
run(List.of(JCMD_BIN, pid, "Thread.dump_to_file", "-format=json", DUMP_FILE));

// после конца первого процесса: события закрепления из diagnostics.jfr
run(List.of(JFR_BIN, "print", "--events", "jdk.VirtualThreadPinned", "--stack-depth", "10", DIAGNOSTICS_JFR));
```

Чтение `pid`, разбор поля `"carrier"` в дампе и пояснения к сводке `ForkJoinPool` лежат в файле [`PinningInspect.java`](../../src/main/java/com/example/vtcourse/t03/demos/diagnostics/PinningInspect.java).

**Шаги.** Нужны два терминала.

1. В первом терминале запустите живой процесс. После `cd /d` приглашение должно начинаться с `D:\`.

   ```bash

   cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\diagnostics
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" "-Djdk.virtualThreadScheduler.parallelism=1" "-XX:StartFlightRecording:dumponexit=true,filename=diagnostics.jfr,jdk.VirtualThreadPinned#threshold=10ms" PinningDiagnosticsDemo.java
   ```

   `-Djdk.virtualThreadScheduler.parallelism=1` — цель планировщика: один **carrier**. Тогда `health-check` не получит второй носитель и будет ждать, если единственный **carrier** закреплён.

   Потолок `jdk.virtualThreadScheduler.maxPoolSize` не задаём: он остаётся 256. Если планировщик захочет добавить запасной платформенный поток, ему есть куда расти. В сводке `size` останется 1 — значит, запасной **carrier** не появился, потому что при **pinning** планировщик не вызывает `tryCompensate`, а не потому что упёрлись в потолок.

   Программа печатает свой `pid`. Число `1960` ниже — пример из проверки. У вас будет другое.

   ```text
   12 ms, main: pid процесса: 1960
   542 ms, tariffs-loader: static-блок Tariffs: качаю тарифы по сети 30 секунд
   642 ms, main: во втором терминале запустите PinningInspect.java и вставьте этот pid
   ```

2. Во втором терминале, пока не прошли 30 секунд, запустите `PinningInspect.java`. `pid` в эту команду не пишите: программа спросит его сама.

   ```bash

   cd /d D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\demos\diagnostics
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java" PinningInspect.java
   ```

   Программа спросит:

   ```text
   Вставьте pid процесса и нажмите Enter:
   ```

   Вставьте число из строки `pid процесса` первого терминала и нажмите Enter. Если `pid` уже известен, его можно передать аргументом: `PinningInspect.java 1960`.

   `PinningInspect` сам вызовет `jcmd Thread.vthread_scheduler`.

   ```text
   java.util.concurrent.ForkJoinPool@262e5d04[Running, parallelism = 1, size = 1, active = 1, running = 0, steals = 1001, tasks = 0, submissions = 1, delayed = 1000]
   ```

   Это `toString()` у `ForkJoinPool` планировщика виртуальных потоков, не у `ForkJoinPool.commonPool()`. `PinningInspect` после этой строки печатает ту же расшифровку. Числа ниже — этот запуск: 1000 заказов, один `tariffs-loader`, один `health-check`.

   - `Running` — планировщик работает. Остановку (`Shutting down` / `Terminated`) не начинали.
   - `parallelism = 1` — цель: сколько **carrier** должно быть. Это значение `jdk.virtualThreadScheduler.parallelism`.
   - `size = 1` — сколько **carrier** сейчас запущено и ещё не завершилось. Совпадает с целью, запасной платформенный поток не появился.
   - `active = 1` — сколько **carrier** сейчас выполняют задачу или берут её из чужой очереди. Единственный носитель занят `tariffs-loader`.
   - `running = 0` — сколько **carrier** не стоят в `wait` или `sleep`. Ноль значит: этот носитель спит внутри закреплённого `Thread.sleep` и задачу при этом не отпустил.
   - `steals = 1001` — сколько задач **carrier** взял не от себя. `main` отправил 1000 заказов, `tariffs-loader` и `health-check`. Worker уже стартовал 1000 заказов и `tariffs-loader`. Это 1001. `health-check` ещё в очереди, в `steals` его нет.
   - `tasks = 0` — сколько задач лежит в очередях самих worker. У виртуальных потоков обычно ноль: они не делают `fork` в локальную очередь worker.
   - `submissions = 1` — сколько задач ждут в очереди планировщика и ещё ни разу не стартовали. Это `health-check`.
   - `delayed = 1000` — сколько задач спят по таймеру и ещё не готовы снова встать в очередь. Это 1000 потоков `order-…` в `sleep`. Они сделали **unmount** и **carrier** не занимают.

   Источник полей `steals` и `delayed` — javadoc `ForkJoinPool`: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/ForkJoinPool.html

   **Цитата:**

   > getStealCount() — Returns an estimate of the total number of completed tasks that were executed by a thread other than their submitter.

   **Перевод:**

   > getStealCount() — возвращает оценку числа завершённых задач, которые выполнил не тот поток, который их отправил.

   **Цитата:**

   > getDelayedTaskCount() — Returns an estimate of the number of delayed (including periodic) tasks scheduled in this pool that are not yet ready to submit for execution.

   **Перевод:**

   > getDelayedTaskCount() — возвращает оценку числа отложенных (включая периодические) задач, которые ещё не готовы отправиться на выполнение.

3. Тот же `PinningInspect` сразу снимет дамп в `threads.json` и напечатает поле `"carrier"` и строки с `clinit`.

   Поле `"carrier": 40` — это не «40 потоков». `40` здесь **javaThreadId** одного платформенного потока-носителя. JVM выдаёт потокам уникальные номера по порядку: `1` часто у `main`, дальше служебные потоки, поэтому первый worker `ForkJoinPool` может получить номер `40`. Имя этого потока — `ForkJoinPool-1-worker-1`. У планировщика по-прежнему **один** **carrier**, как в сводке `size = 1`.

   Строка `"carrier"` есть только у виртуального потока, который сейчас сидит на носителе. У 1000 потоков `order-…` этого поля нет. Поэтому совпадение одно. Строки с `clinit` показывают кадр `PinningDiagnosticsDemo$Tariffs.<clinit>`: этот поток стоит внутри `static`-блока.

   Запись `tariffs-loader` в `threads.json` (откройте файл в IntelliJ и найдите `tariffs-loader`):

   ```text
   "tid": 1041,
   "virtual": true,
   "name": "tariffs-loader",
   "state": "TIMED_WAITING",
   "stack": [
     "java.base\/jdk.internal.misc.Unsafe.park(Native Method)",
     "java.base\/java.lang.VirtualThread.parkOnCarrierThread(VirtualThread.java:842)",
     ...
     "java.base\/java.lang.Thread.sleep(Thread.java:593)",
     "com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo.sleep(PinningDiagnosticsDemo.java:90)",
     "com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo$Tariffs.<clinit>(PinningDiagnosticsDemo.java:29)",
     "com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo.loadTariffs(PinningDiagnosticsDemo.java:44)",
     ...
   ],
   "carrier": 40
   ```

   `PinningInspect` рядом с этой строкой печатает:

   ```text
   "carrier": 40
   40 — это javaThreadId одного carrier, не «40 потоков».
   Этот платформенный поток называется ForkJoinPool-1-worker-1.
   Таких строк 1. Столько виртуальных потоков сейчас закреплено на carrier.
   ```

   Для сравнения запись `order-1`:

   ```text
   "tid": 41,
   "virtual": true,
   "name": "order-1",
   "state": "TIMED_WAITING",
   "stack": [
     "java.base\/java.lang.VirtualThread.parkNanos(VirtualThread.java:807)",
     ...
     "com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo.waitPayment(PinningDiagnosticsDemo.java:39)",
     ...
   ]
   ```

   - `"tid"` — номер этого потока в JVM. У виртуального `tariffs-loader` это `1041`, у платформенного **carrier** — `40`. Это разные потоки и разные номера.
   - `"virtual": true` — запись про виртуальный поток. У **carrier** этого поля нет, либо оно `false`.
   - `"name"` — имя, которое дал `runNamed`.
   - `"state": "TIMED_WAITING"` — поток спит с таймаутом. Оба спят в `Thread.sleep`, по состоянию закреплённый не отличить.
   - `"stack"` — **call stack**. У `tariffs-loader` сверху `Unsafe.park` и `parkOnCarrierThread`: сон идёт на **carrier**. У `order-1` сверху `parkNanos`: поток сошёл с носителя.
   - `"carrier": 40` есть только у `tariffs-loader`. Это **javaThreadId** платформенного потока `ForkJoinPool-1-worker-1`, не количество потоков.
   - У `order-1` поля `"carrier"` нет: после **unmount** номер носителя ему не нужен.
   - `health-check` в дампе пока без имени: он ещё ни разу не запускался, и `runNamed` не успел дать ему имя.

4. Когда первый терминал напишет `все заказы завершены` (около 60 секунд), во втором терминале нажмите Enter. `PinningInspect` сам напечатает события закрепления из `diagnostics.jfr`.

   ```text
   jdk.VirtualThreadPinned {
     duration = 30,0 s
     blockingOperation = "LockSupport.park"
     pinnedReason = "VM call to com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo$Tariffs.<clinit> on stack"
     carrierThread = "ForkJoinPool-1-worker-1" (javaThreadId = 40)
     eventThread = "" (javaThreadId = 1041, virtual)
     stackTrace = [
       ...
       com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo.sleep(long) line: 90
       com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo$Tariffs.<clinit>() line: 29
       com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo.loadTariffs() line: 44
       ...
     ]
   }

   Method                                                      Pinned Count Longest Pinning Total Time Pinned
   ----------------------------------------------------------- ------------ --------------- -----------------
   com.example.vtcourse.t03.demos.diagnostics.PinningDiagnosticsDemo.sleep(long)            1          30,0 s            30,0 s
   ```

   - Событие одно: закреплялся только `tariffs-loader`. 1000 потоков `order-…` событий не дали, потому что сделали **unmount**.
   - `duration = 30,0 s` — сколько виртуальный поток простоял на **carrier** дольше порога. Это `sleep` внутри `static`-блока.
   - `blockingOperation = "LockSupport.park"` — на какой операции поток стоял. `Thread.sleep` внутри паркует поток через `LockSupport.park`.
   - `pinnedReason` — почему нельзя было сделать **unmount**: на стеке кадр JVM `Tariffs.<clinit>`.
   - `carrierThread = "ForkJoinPool-1-worker-1" (javaThreadId = 40)` — тот же единственный **carrier**. `javaThreadId = 40` совпадает с полем `"carrier": 40` в дампе: это номер потока, не количество.
   - `eventThread = ""` — **JFR** (`Java Flight Recorder`) запомнил виртуальный поток до того, как `runNamed` дал ему имя `tariffs-loader`. `javaThreadId = 1041` совпадает с `"tid"` в дампе. Поток узнают по стеку: `loadTariffs` → `Tariffs.<clinit>`.
   - `stackTrace` — кадры Java на момент закрепления. Верхние кадры — `park` и `sleep`, ниже — `Tariffs.<clinit>` и `loadTariffs`.
   - Таблица `pinned-threads`: `Pinned Count` — сколько раз этот метод закреплял поток, `Longest Pinning` — самое долгое закрепление, `Total Time Pinned` — сумма. Здесь один раз, 30 секунд.

**Разбор команд:**

1. `java … PinningDiagnosticsDemo.java` запускает живой процесс с записью **JFR** (`Java Flight Recorder`). `dumponexit=true` сохраняет `diagnostics.jfr` рядом с исходником, когда JVM заканчивает работу.
2. `java … PinningInspect.java` спрашивает `pid` или читает его из аргумента и вызывает `jcmd Thread.vthread_scheduler`: сколько **carrier** у планировщика, сколько из них занято и сколько виртуальных потоков ждёт в очереди.
3. Тот же класс сохраняет дамп всех потоков, включая виртуальные, в `threads.json` и печатает строки с `"carrier"` и `clinit`.
4. После Enter он печатает из `diagnostics.jfr` события `jdk.VirtualThreadPinned` и сводку `pinned-threads`.

Java SE 27 Core Libraries, раздел «Virtual Threads», описывает событие закрепления:

- Источник: https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html

> The jdk.VirtualThreadPinned event indicates that a virtual thread was pinned (and its carrier thread wasn’t freed) for longer than the threshold duration. This event is enabled by default with a threshold of 20 ms. The event describes what operation is blocking the virtual thread and the reason.

RU:

> Событие jdk.VirtualThreadPinned означает, что виртуальный поток был закреплён (и его носитель не освободился) дольше порогового времени. Событие включено по умолчанию с порогом 20 мс. Оно описывает, какая операция блокирует виртуальный поток, и причину.

JEP 444 (JDK Enhancement Proposal 444) объясняет, почему обычный дамп потоков не показывает виртуальные потоки:

- Источник: https://openjdk.org/jeps/444

> Unfortunately the JDK's traditional thread dump, obtained with jstack or jcmd , presents a flat list of threads. This is suitable for dozens or hundreds of platform threads, but is unsuitable for thousands or millions of virtual threads. Accordingly, we will not extend traditional thread dumps to include virtual threads; we will, rather, introduce a new kind of thread dump in jcmd to present virtual threads alongside platform threads, all grouped in a meaningful way.

RU:

> К сожалению, традиционный дамп потоков JDK, который получают через jstack или jcmd, показывает плоский список потоков. Это подходит для десятков или сотен платформенных потоков, но не подходит для тысяч или миллионов виртуальных потоков. Поэтому мы не будем расширять традиционные дампы потоков виртуальными потоками; вместо этого мы введём в jcmd новый вид дампа, который покажет виртуальные потоки рядом с платформенными, сгруппированными осмысленным образом.

**Правило:** закрепление ищут по событию **JFR** (`Java Flight Recorder`) `jdk.VirtualThreadPinned`, а общую картину смотрят в дампе потоков через `jcmd`.

---

## Вопросы для интервью

1. Сервис на JDK 27 запущен с 8 носителями. В нём 1000 виртуальных потоков одновременно входят каждый в свой `synchronized`-блок и внутри ждут ответа базы данных 200 мс. Простаивают ли носители всё это время? Почему?
2. Склад хранит очередь заказов в `synchronized`-методах, и 200 виртуальных потоков-сборщиков ждут новый заказ в `wait()`. Сервис запущен с 8 носителями. Могут ли остальные виртуальные потоки сервиса работать, пока 200 сборщиков ждут? Почему?
3. Класс `Tariffs` в `static`-блоке загружает тарифы по сети, это занимает 2 секунды. JVM выполняет этот `static`-блок в том виртуальном потоке, который первым обратился к `Tariffs`. Что происходит с носителем этого виртуального потока в эти 2 секунды и почему JDK не может снять именно этот поток с носителя?
4. Виртуальный поток вызывает через Foreign Function and Memory API нативную функцию, которая блокируется на 5 секунд. На стеке лежит **native frame**. Добавит ли планировщик второй носитель, пока первый занят? Почему да или нет?
5. Касса магазина одна, и возврат через терминал занимает до секунды. Если касса занята дольше 2 секунд, клиенту нужно сразу ответить «касса занята». Что выбрать: `synchronized` или `ReentrantLock`, и какой метод даст такое поведение?
6. Несколько виртуальных потоков пишут строки в один общий журнал. Запись в журнал стоит в `synchronized`-блоке: монитор защищает этот общий файл. В тот же `synchronized`-блок добавили отправку письма по SMTP (Simple Mail Transfer Protocol). Письмо занимает 300 мс и к записи в журнал не относится. Пока письмо уходит, поток держит монитор журнала. **pinning** нет: `synchronized` носитель не держит. Почему сервис из-за этого отвечает медленно и как исправить?
7. Под нагрузкой сервис отвечает медленно, процессор почти свободен. Есть подозрение, что виртуальные потоки закрепляются на носителях. Журнал **JFR** (`Java Flight Recorder`) пишет событие закрепления не на каждую короткую паузу, а только если виртуальный поток держал **carrier** дольше заданного числа миллисекунд. Как называется это событие? Сколько миллисекунд это число по умолчанию? Какие два поля в событии назовут: на какой операции поток ждал и почему его нельзя было снять с **carrier**?
8. Нужно увидеть, чем заняты 50 000 виртуальных потоков работающего сервиса. Обычный дамп потоков (`jstack`) их не показывает. Почему этот дамп виртуальные потоки не пишет? Каким видом дампа смотрят виртуальные потоки?

---

**Практика:** [03-locks-pinning-tasks.md](03-locks-pinning-tasks.md)
