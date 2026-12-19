# Тема 03. Блокировки и закрепление

> **Статус:** теория · **Дальше:** интервью в чате, затем [практика](03-locks-pinning-tasks.md)

Тема 02 показала выигрыш виртуальных потоков: пока поток ждёт, он делает **unmount**, и **carrier** берёт другую работу. Эта тема разбирает случай, когда ожидание идёт внутри блокировки. Раньше такой поток **carrier** не отпускал. С JDK 24 `synchronized` это больше не делает. Остались редкие случаи **pinning**, и тема показывает, чем они отличаются и как их найти.

---

## Оглавление

- [1. synchronized освобождает carrier](#1-synchronized-освобождает-carrier)
- [2. В каких случаях ещё возможен pinning](#2-в-каких-случаях-ещё-возможен-pinning)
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

С JDK 24 монитором владеет сам виртуальный поток, а не **carrier**. Поэтому при `sleep`, I/O и `wait()` внутри `synchronized` поток делает **unmount**. **carrier** берёт другую работу. Когда ожидание кончилось, тот же виртуальный поток садится на любой свободный **carrier** и по-прежнему владеет монитором. Ожидание чужого монитора ведёт себя так же.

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

Запуск на JDK 27.0.1.1 с одним **carrier** (`-Djdk.virtualThreadScheduler.parallelism=1`), код — `src/main/java/com/example/vtcourse/t03/AccountMonitorDemo.java`:

```java
static class Account {

    final String iban;

    long balance;

    Account(String iban, long balance) {
        this.iban = iban;
        this.balance = balance;
    }
}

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

## 2. В каких случаях ещё возможен pinning

`synchronized` больше не держит **carrier**. Оставшийся **pinning** связан не с монитором, а с тем, как JVM делает **unmount**.

У каждого виртуального потока есть свой **call stack** — стек вызовов. Это список кадров. Один **stack frame** — запись одного незавершённого вызова метода: локальные переменные и адрес возврата.

Когда виртуальный поток ждёт (`sleep`, сеть, чужой монитор), JVM копирует его **call stack** с **потока-носителя** в **Java heap**. После этого **поток-носитель** свободен и может выполнить другой виртуальный поток. Это и есть **unmount**.

Скопировать можно только кадры Java-методов. Если на **call stack** лежит **native frame**, копия в **Java heap** невозможна. Тогда виртуальный поток остаётся на **потоке-носителе**. Это оставшийся **pinning**.

**native frame** разработчик руками на стек не кладёт. Кадр появляется сам, когда код вызывает метод с модификатором `native` (через JNI) или внешнюю функцию через Foreign Function & Memory API, либо когда внутри работает сама JVM, например инициализация класса. JNI — способ вызвать из Java код на C или C++. Foreign Function & Memory API — способ JDK вызвать функцию из `.dll` или `.so` без ручного JNI.

Логика программы от **pinning** не ломается. Ломается масштаб: закреплённый **carrier** не берёт другие виртуальные потоки. Планировщик взамен новый **carrier** не добавляет. Если закреплены все **carrier**, очередь виртуальных потоков стоит.

**pinning** возможен в следующих случаях.

1. Виртуальный поток вызывает `native`-метод или внешнюю функцию и внутри этого вызова блокируется.

   Пример. Сервис ставит печать на PDF через библиотеку на C:

   ```java
   class PdfStamp {
       static {
           System.loadLibrary("pdfstamp");
       }

       native void stamp(byte[] pdf);
   }

   pdfStamp.stamp(document);
   ```

   Вызов `stamp` — это не Java-байткод. JVM кладёт на **call stack** **native frame**. Пока библиотека ждёт файл или сеть, виртуальный поток нельзя отмонтировать, и **поток-носитель** простаивает.

Случаи 2–4 ниже проверены запуском на JDK 27.0.1.1. В каждом опыте, кроме бизнес-потоков `checkout`, есть виртуальный поток `health-check`. Он стартует через 100 мс и только печатает строку. Если `health-check` отвечает сразу, **carrier** свободен. Если `health-check` ждёт, **carrier** закреплён.

2. Виртуальный поток блокируется внутри инициализатора класса, то есть в блоке `static { … }`.

   Пример. Сервис оформления заказов при первом обращении к классу `Tariffs` качает тарифы по сети. Сеть здесь имитирует `sleep(300)`. Код — `src/main/java/com/example/vtcourse/t03/TariffInitPinningDemo.java`:

   ```java
   static class Tariffs {
       static final Map<String, Integer> RATES;

       static {
           // загрузка тарифов по сети
           sleep(300);

           RATES = Map.of("standard", 100);
       }
   }

   static void checkout() {
       int rate = Tariffs.RATES.get("standard");
   }
   ```

   Запуск с одним **carrier** (`parallelism=1`, `maxPoolSize=1`):

   ```text
   245 ms, checkout-1: static-блок Tariffs: качаю тарифы по сети
   547 ms, checkout-1: static-блок Tariffs: тарифы загружены
   551 ms, health-check: health-check ответил
   pinned checkout-1, 298 ms, VM call to Tariffs.<clinit> on stack
   ```

   - JVM выполняет `static`-блок как часть своей работы, в методе `<clinit>`. Поэтому на **call stack** `виртуального потока` `checkout-1` лежит кадр JVM.
   - Пока `checkout-1` ждёт сеть внутри `static`-блока, JVM не может сделать `unmount`. `checkout-1` держит единственный **carrier** `298 мс`.
   - `health-check` стартовал, пока `static`-блок ещё спал, но ответил только на `551 мс`, после конца `static`-блока.

3. Виртуальный поток ждёт, пока другой `виртуальный поток` закончит инициализацию того же класса.

   Пример. Три запроса `checkout` почти одновременно впервые обращаются к `Tariffs`. `static`-блок выполняет только один `виртуальный поток`. Два других ждут, пока инициализация закончится.

   Здесь важно, как код обращается к классу. В JDK 26 это ожидание переделали: если код читает поле `Tariffs.RATES`, вызывает `static`-метод или делает `new`, ждущий `виртуальный поток` делает `unmount`. Если код инициализирует класс через `Class.forName`, ждущий `виртуальный поток` по-прежнему закрепляет **carrier**.

   `Class.forName` в бизнес-коде встречается, когда имя класса берут из конфигурации: старая загрузка JDBC-драйвера `Class.forName("org.postgresql.Driver")` или плагин, имя которого записано в `application.yml`.

   ```java
   // вариант 1: обычное чтение поля
   int rate = Tariffs.RATES.get("standard");

   // вариант 2: класс по имени из конфигурации
   Class.forName("com.example.Tariffs");
   ```

   Запуск с двумя **carrier** (`parallelism=2`, `maxPoolSize=2`). Первый **carrier** занят `виртуальным потоком`, который выполняет `static`-блок, как в случае 2. По второму **carrier** видно, держат ли его ждущие `виртуальные потоки`:

   ```text
   вариант 1, Tariffs.RATES:
   367 ms, health-check: health-check ответил
   571 ms, checkout-2: static-блок Tariffs: тарифы загружены

   вариант 2, Class.forName:
   556 ms, checkout-2: static-блок Tariffs: тарифы загружены
   558 ms, health-check: health-check ответил
   pinned checkout-1, 300 ms, Waited for initialization of Tariffs by another thread
   ```

   - В варианте 1 `health-check` ответил на `367 мс`, ещё до конца `static`-блока. Ждущие `виртуальные потоки` сделали `unmount` и не заняли второй **carrier**.
   - В варианте 2 `health-check` ответил только на `558 мс`. Ждущий `виртуальный поток` `checkout-1` держал второй **carrier** `300 мс`.

4. Виртуальный поток блокируется, пока **ClassLoader** загружает класс при первом обращении к нему.

   **ClassLoader** — объект, который находит файл `.class` и передаёт его байты в JVM. Обычно он читает класс с локального диска за доли миллисекунды. Медленно бывает, когда классы плагина лежат в удалённом JAR.

   Пример. Сервис подключает правило скидки как плагин из удалённого JAR. Класс `Checkout` при первом вызове делает `new DiscountRule()`. JVM просит **ClassLoader** плагина найти `DiscountRule`, и **ClassLoader** качает класс по сети. Сеть здесь имитирует `sleep(300)`. Код — `src/main/java/com/example/vtcourse/t03/PluginLoadPinningDemo.java`:

   ```java
   // ClassLoader плагина: класс лежит в удалённом JAR
   protected Class<?> loadClass(String name, boolean resolve) {
       // скачивание класса по сети
       sleep(300);

       byte[] bytes = readBytes(name);

       return defineClass(name, bytes, 0, bytes.length);
   }

   // класс Checkout из того же плагина
   public void run() {
       int percent = new DiscountRule().percent();
   }
   ```

   Запуск с одним **carrier**:

   ```text
   721 ms, checkout-1: ClassLoader: качаю DiscountRule из удалённого JAR
   1028 ms, checkout-1: скидка 10%
   1029 ms, health-check: health-check ответил
   pinned checkout-1, 298 ms, Freeze or preempt failed
   ```

   - Метод `loadClass` вызывает сама JVM, когда встречает `new DiscountRule()`. Поэтому под кадром `loadClass` на **call stack** лежит кадр JVM.
   - Пока `loadClass` ждёт сеть, JVM не может сделать `unmount`. `checkout-1` держит **carrier** `298 мс`, и `health-check` ждёт до `1029 мс`.

В обычном приложении на Spring Boot эти случаи почти не встречаются. Контроллер, `@Service` и JDBC-драйвер PostgreSQL работают на Java-байткоде, без `native`-методов. Spring создаёт **bean** в `ApplicationContext`, а не качает данные в `static { … }`. Классы приложения лежат в локальном JAR, и **ClassLoader** читает их быстро.

**pinning** появляется в четырёх ситуациях: в `static`-блоке есть сеть или диск, класс инициализируют через `Class.forName`, плагин грузят из удалённого JAR или подключена библиотека с `native`-методами, например печать PDF.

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

JEP 491 вышел в JDK 24. В JDK 26 ожидание чужой инициализации класса переделали, поэтому третий пункт цитаты на JDK 27 действует только для пути через `Class.forName` и других нативных вызовов:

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

JEP 444 говорит, что планировщик не компенсирует закрепление:

- Источник: https://openjdk.org/jeps/444

> The scheduler does not compensate for pinning by expanding its parallelism.

RU:

> Планировщик не компенсирует закрепление увеличением своего параллелизма.

**Правило.**

На JDK 27 `виртуальный поток` закрепляется на **потоке-носителе**, если ждёт, пока на его **call stack** лежит **native frame** или кадр JVM.

  - Так бывает в четырёх ситуациях: `native`-вызов, ожидание сети или диска внутри `static`-блока, ожидание чужой инициализации класса через `Class.forName` и медленная загрузка класса через **ClassLoader**.

Поэтому в `static`-блоке не ходят в сеть и не читают файлы.

  - Тарифы и другие данные загружают в **bean** при старте приложения, а не в `static { … }` при первом обращении к классу.

---

## 3. synchronized или ReentrantLock

После JEP 491 виртуальные потоки на выбор блокировки не влияют. `synchronized` **carrier** больше не держит. Значит, `ReentrantLock` берут не «чтобы не было pinning», а только если нужен таймаут, прерывание ожидания или честная очередь.

`synchronized` короче. Монитор освобождается сам при выходе из блока, даже если блок бросил **exception**.

`ReentrantLock` даёт то, чего у монитора нет:

- `tryLock(timeout)` ждёт блокировку не дольше заданного времени и возвращает `false`, если не дождался;
- `lockInterruptibly()` позволяет прервать ожидание блокировки через `interrupt()`;
- `new ReentrantLock(true)` пропускает потоки в порядке очереди.

Блокировку держат как можно меньше. Если виртуальный поток выполняет I/O под блокировкой, остальные виртуальные потоки выстраиваются в очередь у этой блокировки, а не у **carrier**.

**Бизнес-пример.** В магазине одна фискальная касса на возвраты. Два клиента почти одновременно нажимают «оформить возврат» в приложении. Каждый HTTP-запрос в Spring Boot с виртуальными потоками — отдельный виртуальный поток. Оба вызывают один метод `refund` одного объекта кассы. Терминал кассы занят 3 секунды.

С `synchronized` второй виртуальный поток ждал бы все 3 секунды у монитора. HTTP-запрос клиента висел бы, пока касса не закончит чужой возврат.

С `ReentrantLock.tryLock(2, SECONDS)` второй виртуальный поток ждёт не дольше 2 секунд. Если кассу не отдали, метод возвращает «касса занята», и клиент сразу видит ответ.

Код — `src/main/java/com/example/vtcourse/t03/RefundDeskDemo.java`:

```java
static final ReentrantLock cashbox = new ReentrantLock();

static String refund(String orderId) throws InterruptedException {
    if (!cashbox.tryLock(2, TimeUnit.SECONDS)) {
        return orderId + ": касса занята, возврат поставлен в очередь";
    }

    try {
        Thread.sleep(3000); // терминал кассы проводит возврат
        return orderId + ": возврат выполнен";
    } finally {
        cashbox.unlock();
    }
}

public static void main(String[] args) throws InterruptedException {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        executor.submit(() -> printRefund("order-1"));
        Thread.sleep(50);
        executor.submit(() -> printRefund("order-2"));
    }
}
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

Оставшийся **pinning** в работающем сервисе сам себя не показывает. Нужно увидеть, что виртуальный поток стоял на **carrier** дольше порога, на какой операции и почему не смог сделать **unmount**.

Для этого в JDK есть событие JFR `jdk.VirtualThreadPinned`. Оно включено по умолчанию с порогом 20 мс. Поле `blockingOperation` называет операцию, на которой поток стоял. Поле `pinnedReason` называет причину, по которой поток не сошёл с **carrier**. Событие хранит стек вызовов.

Список всех потоков, включая виртуальные, даёт команда `jcmd <pid> Thread.dump_to_file -format=json <file>`. Обычный `jstack` виртуальные потоки не пишет.

Сколько **carrier** у планировщика и сколько виртуальных потоков ждёт в очереди, показывает `jcmd <pid> Thread.vthread_scheduler`.

Аналогия. У диспетчера есть журнал. Если машина простояла с заказом дольше 20 мс, диспетчер записывает, где и почему. Ещё у диспетчера есть сводка: сколько машин работает и сколько заказов ждёт.

- Журнал простоев — событие JFR `jdk.VirtualThreadPinned`.
- Список всех заказов — дамп через `jcmd Thread.dump_to_file`.
- Сводка диспетчера — `jcmd Thread.vthread_scheduler`.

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
4. Четвёртая команда показывает, сколько **carrier** у планировщика и сколько виртуальных потоков ждёт в очереди.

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
