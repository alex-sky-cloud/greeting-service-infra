# 00. ReentrantLock: что это и как он работает

<a id="l0-oglavlenie"></a>

## Оглавление

- [Проблема: два потока меняют одни данные](#l0-problema)
- [Что такое ReentrantLock](#l0-chto-takoe)
- [Как он работает: термины по одному](#l0-terminy)
- [Что делает lock](#l0-lock)
- [История одного lock шаг за шагом](#l0-istoriya)
  - [Шаги 1 и 2: свободный lock и первый захват](#l0-shag-1)
  - [Шаг 3: повторный захват тем же потоком](#l0-shag-3)
  - [Шаг 4: второй поток ждёт в очереди](#l0-shag-4)
  - [Шаг 5: освобождение и пробуждение](#l0-shag-5)
- [Зачем unlock стоит в finally](#l0-finally)
- [Nonfair и fair](#l0-fair)
- [tryLock и lockInterruptibly](#l0-trylock)
- [Condition: await и signal](#l0-condition)
- [ReentrantLock и virtual threads](#l0-virtual)
- [Сравнение с synchronized](#l0-synchronized)
- [Тезисные выводы](#l0-vyvody)

---

<a id="l0-problema"></a>

## Проблема: два потока меняют одни данные

**Поток** это отдельная цепочка выполнения кода. В программе много потоков работают одновременно.

Проблемы начинаются, когда несколько потоков меняют одни и те же данные. Такие данные называют общими.

Возьмём бизнес-пример. Интернет-магазин обрабатывает заказы. Четыре работника, то есть четыре потока, обрабатывают заказы одновременно. После каждого заказа работник увеличивает общий счётчик обработанных заказов.

**Что делает пример.** Он запускает четыре потока. Каждый поток обрабатывает 100000 заказов и после каждого увеличивает общий счётчик на 1. Потом программа печатает итог.

**Что он показывает.** Итог должен быть 400000. Пример показывает, что без защиты общих данных итог получается неверным.

Переменные примера.

- `processedOrders`. Счётчик обработанных заказов. Значение в фигурных скобках это начальное значение, в начале обработано 0 заказов.
- Счётчик лежит в массиве из одного элемента, потому что лямбда не может менять локальную переменную типа `int`. Но лямбда может менять содержимое массива. Поэтому массив работает как коробка для одного числа.
- `work`. Задача одного работника. Её выполняет каждый из четырёх потоков.
- `workers`. Список запущенных потоков.

```java
public static void main(String[] args) throws Exception {
    // processedOrders: счётчик обработанных заказов, в начале 0
    // Массив из одного элемента нужен, потому что лямбда не может менять локальную переменную int
    int[] processedOrders = {0};
    // work: задача одного работника, он обрабатывает 100000 заказов
    Runnable work = () -> {
        // i: номер заказа у одного работника, цикл идёт от 0 до 99999
        for (int i = 0; i < 100_000; i++) {
            // Один заказ обработан, увеличиваем счётчик на 1
            processedOrders[0]++;
        }
    };
    // workers: список из четырёх работников, то есть четырёх потоков
    List<Thread> workers = IntStream.range(0, 4)
            // Создаём обычный поток с именем worker-0, worker-1 и так далее и сразу запускаем его
            .mapToObj(i -> Thread.ofPlatform().name("worker-" + i).start(work))
            // Собираем запущенные потоки в список
            .toList();
    // Ждём, пока каждый работник закончит
    for (Thread worker : workers) {
        worker.join();
    }
    // Печатаем, сколько заказов должно быть и сколько получилось
    System.out.println("Ожидали обработать 400000 заказов, обработано: " + processedOrders[0]);
}
```

Вывод программы:

```text
Ожидали обработать 400000 заказов, обработано: 111381
```

Мы ждали 400000, а получили меньше. Часть увеличений счётчика потерялась. Каждый запуск даёт свой результат.

**Почему так.** Нужно понять, что на самом деле делает строка `processedOrders[0]++`.

Компилятор Java превращает код в **байткод**. Байткод это набор простых команд для JVM. JVM выполняет их по одной.

Строка `processedOrders[0]++` превращается в такие команды.

- **iconst_0**. Положить число 0, это номер элемента массива.
- **dup2**. Скопировать ссылку на массив и номер элемента, чтобы использовать их дважды.
- **iaload**. Прочитать текущее значение счётчика.
- **iconst_1**. Положить число 1.
- **iadd**. Сложить прочитанное значение и 1.
- **iastore**. Записать результат обратно в массив.

Значит, увеличение счётчика состоит из трёх главных шагов: прочитать командой **iaload**, прибавить командой **iadd**, записать командой **iastore**. Шаги выполняются не одним неделимым действием. Другой поток может выполнить свои команды между ними.

Вот как теряется заказ.

- Счётчик равен 5.
- Поток A выполнил **iaload** и получил 5.
- Поток B тоже выполнил **iaload** и получил 5.
- Оба выполнили **iadd** и получили 6.
- Оба выполнили **iastore** и записали 6.
- Обработано два заказа, а счётчик вырос только на 1.

Такая ошибка называется **race condition**. Это ошибка, при которой результат зависит от того, в каком порядке потоки выполнили свои шаги.

---

<a id="l0-chto-takoe"></a>

## Что такое ReentrantLock

**ReentrantLock** это класс из пакета `java.util.concurrent.locks`. Его объект называют **lock**. Он пускает в защищённый участок кода только один поток за раз. Остальные потоки ждут своей очереди.

Защищённый участок кода называют **critical section**. В примере это одна строка `processedOrders[0]++`.

У lock два основных метода.

- `lock`. Поток берёт lock. Если lock занят другим потоком, поток ждёт.
- `unlock`. Поток отпускает lock. Следующий ждущий поток может его взять.

Для наглядности. Lock похож на ключ от одной комнаты. Ключ у одного человека, остальные ждут у двери. Но механизм lock нужно понимать буквально, и ниже он описан по шагам.

**Что делает следующий пример.** Он повторяет прошлый пример, но строка `processedOrders[0]++` стоит между вызовами `lock` и `unlock`.

**Что он показывает.** Итог теперь всегда равен 400000. Пока один поток увеличивает счётчик, остальные ждут.

Новая переменная `lock` это один общий lock на всех работников.

```java
public static void main(String[] args) throws Exception {
    // processedOrders: счётчик обработанных заказов, в начале 0, хранится в массиве из одного элемента
    int[] processedOrders = {0};
    // lock: общий lock, он пускает к счётчику только один поток за раз
    ReentrantLock lock = new ReentrantLock();
    // work: задача одного работника, он обрабатывает 100000 заказов
    Runnable work = () -> {
        // i: номер заказа у одного работника
        for (int i = 0; i < 100_000; i++) {
            // Берём lock, если он занят, поток ждёт
            lock.lock();
            try {
                // Один заказ обработан, увеличиваем счётчик на 1, сюда входит только один поток
                processedOrders[0]++;
            } finally {
                // Отпускаем lock, даже если выше случится exception
                lock.unlock();
            }
        }
    };
    // workers: список из четырёх работников, то есть четырёх потоков
    List<Thread> workers = IntStream.range(0, 4)
            // Создаём обычный поток и сразу запускаем его
            .mapToObj(i -> Thread.ofPlatform().name("worker-" + i).start(work))
            // Собираем запущенные потоки в список
            .toList();
    // Ждём, пока каждый работник закончит
    for (Thread worker : workers) {
        worker.join();
    }
    // Печатаем, сколько заказов должно быть и сколько получилось
    System.out.println("Ожидали обработать 400000 заказов, обработано: " + processedOrders[0]);
}
```

Вывод программы:

```text
Ожидали обработать 400000 заказов, обработано: 400000
```

Потерь нет. Переменная `processedOrders` здесь та же, что и раньше.

---

<a id="l0-terminy"></a>

## Как он работает: термины по одному

Дальше каждый термин объясняется до того, как он появляется на схемах.

- **state**. 
  - Целое число внутри **lock**. 
  - Оно показывает, занят ли **lock**. 
  - Значение **0** значит, что **lock** свободен. 
  - Значение больше нуля значит, что **lock** занят. 
  - Само значение показывает, сколько раз владелец взял **lock**.
- **owner**. 
  - Владелец **lock**, то есть поток, который держит **lock** прямо сейчас. 
  - В коде JDK он хранится в поле `exclusiveOwnerThread`. 
  - Если lock свободен, там лежит `null`.
- **hold count**. (как такового поля в исходном коде нет... см. пояснение ниже)
  - Сколько раз владелец взял **lock**. 
  - Для **ReentrantLock** это то же число, что **state**. 
  - Метод `getHoldCount` возвращает его.

---

## state

Целое число внутри **lock**. 

Показывает, занят ли lock:
  - `0` — lock свободен;
  - больше `0` — lock занят.

Для `ReentrantLock` само значение показывает, сколько раз владелец взял **lock**.

## owner

- Владелец **lock** — поток, который держит **lock** прямо сейчас. 
- В JDK он хранится в поле `exclusiveOwnerThread`. 
- Если lock свободен, там лежит `null`.

## hold count
 - Сколько раз владелец взял lock. 
   - Для `ReentrantLock` это то же значение, что `state`, но `отдельной переменной `holdCount` **нет**. 
   - Метод `getHoldCount()` возвращает `state`, если его вызвал владелец, и `0`, если **lock** держит другой поток.

```java
// AbstractQueuedSynchronizer
private volatile int state;
private transient Thread exclusiveOwnerThread;

// ReentrantLock.Sync
final boolean isHeldExclusively() {
  return getExclusiveOwnerThread() == Thread.currentThread();
}

final int getHoldCount() {
  return isHeldExclusively() ? getState() : 0;
}
```

 - `isHeldExclusively()` проверяет, является ли текущий поток владельцем lock. 
   - Он сравнивает поток, который хранится в `exclusiveOwnerThread`, с `Thread.currentThread()`.

Дальше работает `тернарный оператор`:

```java

isHeldExclusively() ? getState() : 0
```
- Он читается так: 
  - если текущий поток владеет **lock** — вернуть getState() (что покажет, сколько раз текущий поток взял блокировку), иначе вернуть 0 (что означает, что монитор `lock` свободен).

`state` и `exclusiveOwnerThread` не дублируют друг друга: `state` показывает количество захватов, а `exclusiveOwnerThread` — кто именно захватил lock.

**Пример**

Допустим, **Поток №1** взял **lock** `три раза`. 
 - Тогда:

```java
state = 3;
exclusiveOwnerThread = Поток №1.
```

- Если **Поток №1** вызовет **getHoldCount()**, то **isHeldExclusively()** вернёт `true`, и метод вернёт `state`, то есть **3**.

- Если **Поток №2** вызовет `getHoldCount()`, то `isHeldExclusively()` вернёт `false`, потому что владелец — не **Поток №2**, а **Поток №1**. 
- Метод вернёт **0**, хотя **state** по-прежнему равно 3, но для другого потока (**Поток №1**), который на текущий момент является владельцем монитора объекта `lock` и захватил его 3 раза.

---

- **CAS**. Операция `compare and set`. 
  - Она записывает новое значение в поле, только если сейчас там лежит ожидаемое. 
  - Вся операция `CAS` неделимая, то есть другой поток не может вклиниться посередине. 
  - Для `state` она вызывается как `compareAndSetState(0, 1)`. 
  - Это значит: записать `1` в **state**, только если сейчас в **state** `0`. 
  - Если два потока вызовут её одновременно, успех получит только один.
  
- **очередь ожидания**. Список потоков, которые не смогли взять lock. Они стоят в порядке прихода.
  - Двусвязный список узлов `Node` внутри `AbstractQueuedSynchronizer`. 
  - Потоки, не сумевшие взять `lock`, стоят в порядке прихода; каждый узел (`Node`) хранит `Thread`, который соотвествует потоку, который пытается захватить монитор объекта.

```java

static final class Node {
    volatile Node prev;
    volatile Node next;
    volatile Thread thread;
    volatile int waitStatus;
}

private transient volatile Node head;
private transient volatile Node tail;
```


- **park**. 
  - Поток засыпает. 
  - Он переходит в состояние `WAITING` и не выполняется. Если используется `tryLock` с таймаутом, то поток имеет состояние - `TIMED_WAITING`.
  - Пока поток спит, он не выполняет свой код.
  
  
- **unpark**. 
  - Другой поток будит спящий поток.
  - Выдаёт `целевому потоку` **разрешение** (permit). 
  - Если поток запаркован, он просыпается; если нет, вызов `park` позже вернётся сразу. 
  - Разрешения не накапливаются: их не может быть больше одного.



- **reentrant**. 
  - Слово значит «допускающий повторный вход». 
  - Поток, который уже владеет `lock`, может взять его ещё раз и не блокируется.

На схемах ниже потоки называются T1, T2, T3 и так далее. Это просто имена потоков.

Все эти поля и очередь лежат внутри ReentrantLock. Сам `ReentrantLock` хранит объект `Sync`. Класс `Sync` наследует `AbstractQueuedSynchronizer`. Именно там лежат state, очередь ожидания и вызовы park и unpark. Чтобы посмотреть, в IntelliJ IDEA поставь курсор на `Sync` и нажми Ctrl+B.

![Два поля lock: state и owner](images/lesson00-state-owner.png)

*Рис. 1. Слева lock свободен: state равен 0, а владельца нет. Справа поток T1 вызвал lock, операция compareAndSetState записала 1 в state, и T1 стал владельцем.*

---

<a id="l0-lock"></a>

## Что делает lock

Когда поток вызывает `lock`, возможны три случая.

- **Первый случай.** State равен 0. Поток вызывает `compareAndSetState(0, 1)`. Если она прошла, поток становится owner.
- **Второй случай.** Owner уже этот поток. Он берёт lock повторно, и state увеличивается на 1. Ждать не нужно.
- **Третий случай.** Lock занят другим потоком. Поток встаёт в очередь ожидания и засыпает.

Метод `unlock` делает обратное. Он уменьшает state на 1. Когда state стал 0, owner очищается, и lock свободен.

![Что происходит при вызове lock](images/lesson00-lock-path.png)

*Рис. 2. Поток, который вызвал lock, попадает ровно в один из трёх случаев. Он берёт свободный lock, повторно берёт свой lock или засыпает в очереди.*

---

<a id="l0-istoriya"></a>

## История одного lock шаг за шагом

Пройдём весь путь lock на примере потоков T1, T2 и T3.

<a id="l0-shag-1"></a>

### Шаги 1 и 2: свободный lock и первый захват

- Lock только что создан. State равен 0, owner пустой.
- Поток T1 вызывает `lock`. Операция `compareAndSetState(0, 1)` проходит.
- State становится 1, и T1 становится owner.

Это то, что показывает рисунок 1.

<a id="l0-shag-3"></a>

### Шаг 3: повторный захват тем же потоком

- T1 вызывает `lock` ещё раз, например из вложенного метода.
- Owner уже T1. Это второй случай из предыдущего раздела.
- State растёт до 2, а hold count становится равен 2.
- T1 должен вызвать `unlock` два раза. После первого state равен 1. После второго state равен 0, и lock свободен.

**Что делает следующий пример.** Один поток `main` берёт lock два раза и отпускает его два раза. После каждого шага пример печатает, занят ли lock и сколько раз его взял поток.

**Что он показывает.** Число взятий растёт 1, 2 и убывает 1, 0. Лишний `unlock` бросает exception.

```java
public static void main(String[] args) throws Exception {
    // lock: lock, который будет брать один и тот же поток main
    ReentrantLock lock = new ReentrantLock();
    // getHoldCount показывает, сколько раз текущий поток взял lock, isLocked показывает, занят ли lock
    System.out.println("Свободный lock: занят = " + lock.isLocked() + ", взят раз = " + lock.getHoldCount());
    // processOrder берёт lock первый раз
    lock.lock();
    System.out.println("lock 1: занят = " + lock.isLocked() + ", взят раз = " + lock.getHoldCount());
    // applyDiscount вызывается из processOrder и берёт тот же lock второй раз
    lock.lock();
    System.out.println("lock 2: занят = " + lock.isLocked() + ", взят раз = " + lock.getHoldCount());
    // applyDiscount закончился и отпускает lock один раз
    lock.unlock();
    System.out.println("unlock 1: занят = " + lock.isLocked() + ", взят раз = " + lock.getHoldCount());
    // processOrder закончился и отпускает lock второй раз
    lock.unlock();
    System.out.println("unlock 2: занят = " + lock.isLocked() + ", взят раз = " + lock.getHoldCount());
    try {
        // Лишний unlock, когда lock никем не взят
        lock.unlock();
    } catch (IllegalMonitorStateException e) {
        // Java сообщает, что поток не владеет lock
        System.out.println("Лишний unlock бросил " + e.getClass().getSimpleName());
    }
}
```

Вывод программы:

```text
Свободный lock: занят = false, взят раз = 0
lock 1: занят = true, взят раз = 1
lock 2: занят = true, взят раз = 2
unlock 1: занят = true, взят раз = 1
unlock 2: занят = false, взят раз = 0
Лишний unlock бросил IllegalMonitorStateException
```

![Повторный захват lock](images/lesson00-reentrant.png)

*Рис. 3. Поток T1 берёт lock два раза, и state растёт до 2. Потом T1 отпускает lock два раза, state убывает до 0, а owner очищается.*

<a id="l0-shag-4"></a>

### Шаг 4: второй поток ждёт в очереди

- T1 держит lock, state равен 2.
- Поток T2 вызывает `lock`. Его `compareAndSetState(0, 1)` не проходит, потому что state не равен 0.
- Owner не T2, поэтому второй случай не подходит.
- T2 встаёт в очередь ожидания и засыпает. Это park.
- Поток T3 делает то же самое и встаёт за T2.

**Что делает следующий пример.** Поток `main` берёт lock. Потоки T2 и T3 пытаются его взять и встают в очередь. Пример печатает состояние lock и состояния потоков.

**Что он показывает.** Ждущие потоки лежат в очереди и находятся в состоянии WAITING. После `unlock` они получают lock по очереди.

```java
public static void main(String[] args) throws Exception {
    // lock: общий lock
    ReentrantLock lock = new ReentrantLock();
    // main берёт lock и не отпускает его, пока не закончит проверки
    lock.lock();
    // t2: поток, который пытается взять занятый lock
    Thread t2 = Thread.ofPlatform().name("T2").start(() -> {
        // T2 вызывает lock, но lock занят, поэтому T2 встаёт в очередь и засыпает
        lock.lock();
        try {
            // Эта строка выполнится, только когда T2 получит lock
            System.out.println("T2 получил lock");
        } finally {
            // T2 отпускает lock
            lock.unlock();
        }
    });
    // Ждём, пока T2 встанет в очередь
    while (!lock.hasQueuedThread(t2)) {
        Thread.onSpinWait();
    }
    // t3: второй поток, который пытается взять занятый lock
    Thread t3 = Thread.ofPlatform().name("T3").start(() -> {
        // T3 встаёт в очередь после T2
        lock.lock();
        try {
            // Эта строка выполнится, только когда T3 получит lock
            System.out.println("T3 получил lock");
        } finally {
            // T3 отпускает lock
            lock.unlock();
        }
    });
    // Ждём, пока T3 встанет в очередь
    while (!lock.hasQueuedThread(t3)) {
        Thread.onSpinWait();
    }
    // Печатаем, занят ли lock и сколько раз его взял main
    System.out.println("Lock занят = " + lock.isLocked() + ", main взял его раз: " + lock.getHoldCount());
    // Печатаем, сколько потоков стоит в очереди
    System.out.println("Потоков в очереди: " + lock.getQueueLength());
    // WAITING значит, что поток спит и ничего не выполняет
    System.out.println("Состояние T2 = " + t2.getState() + ", состояние T3 = " + t3.getState());
    // main отпускает lock, и очередь начинает двигаться
    lock.unlock();
    // Ждём, пока оба потока закончат
    t2.join();
    t3.join();
}
```

Вывод программы:

```text
Lock занят = true, main взял его раз: 1
Потоков в очереди: 2
Состояние T2 = WAITING, состояние T3 = WAITING
T2 получил lock
T3 получил lock
```

![Очередь ожидания](images/lesson00-contention.png)

*Рис. 4. Пока T1 держит lock, у T2 и T3 операция compareAndSetState не проходит. Они встают в очередь ожидания в порядке прихода и спят.*

<a id="l0-shag-5"></a>

### Шаг 5: освобождение и пробуждение

- T1 вызывает `unlock` два раза. State убывает 2, 1, 0.
- Когда state стал 0, owner очищается.
- T1 будит первого в очереди, то есть T2. Это unpark.
- T2 просыпается и сам вызывает `compareAndSetState(0, 1)`. Операция проходит, потому что state снова 0.
- T2 становится owner и выходит из очереди. Первым в очереди остаётся T3.

Значит, `unlock` только освобождает lock и будит соседа. Взять lock должен сам проснувшийся поток.

В примере выше потоки получили lock в порядке очереди: сначала T2, потом T3.

![Освобождение lock](images/lesson00-unlock.png)

*Рис. 5. После последнего unlock state равен 0, и T1 будит первого в очереди. Проснувшийся T2 берёт lock, а T3 становится первым в очереди.*

---

<a id="l0-finally"></a>

## Зачем unlock стоит в finally

Если поток взял lock, а потом упал с exception, не вызвав `unlock`, lock останется занятым. Owner останется прежним, state не уменьшится, и остальные потоки будут ждать вечно. Поэтому `unlock` стоит в блоке `finally`. Он выполняется и после exception.

**Что делает следующий пример.** Два потока берут каждый свой lock и падают с exception. Поток `bad-worker` не вызывает `unlock`. Поток `good-worker` вызывает `unlock` в `finally`. Потом `main` пробует взять оба lock.

**Что он показывает.** Lock без `finally` остаётся занятым навсегда, а lock с `finally` свободен.

```java
public static void main(String[] args) throws Exception {
    // lockWithoutFinally: lock, для которого unlock не вызывается
    ReentrantLock lockWithoutFinally = new ReentrantLock();
    // lockWithFinally: lock, который освобождается в блоке finally
    ReentrantLock lockWithFinally = new ReentrantLock();
    // handler: печатает имя потока и причину, когда поток упал с exception
    Thread.UncaughtExceptionHandler handler =
            (thread, error) -> System.out.println(thread.getName() + " упал: " + error.getMessage());
    // badWorker: берёт lock, падает с exception и не вызывает unlock
    Thread badWorker = Thread.ofPlatform().name("bad-worker").uncaughtExceptionHandler(handler).start(() -> {
        // Берём lock
        lockWithoutFinally.lock();
        // Имитируем ошибку при обработке заказа, unlock не вызывается
        throw new IllegalStateException("ошибка при обработке заказа");
    });
    // goodWorker: берёт lock, падает с exception, но unlock стоит в finally
    Thread goodWorker = Thread.ofPlatform().name("good-worker").uncaughtExceptionHandler(handler).start(() -> {
        // Берём lock
        lockWithFinally.lock();
        try {
            // Имитируем ту же ошибку
            throw new IllegalStateException("ошибка при обработке заказа");
        } finally {
            // finally выполняется даже после exception, поэтому lock освобождается
            lockWithFinally.unlock();
        }
    });
    // Ждём, пока оба потока завершатся
    badWorker.join();
    goodWorker.join();
    // main пробует взять первый lock, tryLock возвращает false, если lock занят
    System.out.println("Без finally: lock занят = " + lockWithoutFinally.isLocked()
            + ", main смог взять lock = " + lockWithoutFinally.tryLock());
    // main пробует взять второй lock
    System.out.println("С finally: lock занят = " + lockWithFinally.isLocked()
            + ", main смог взять lock = " + lockWithFinally.tryLock());
}
```

Вывод программы:

```text
bad-worker упал: ошибка при обработке заказа
good-worker упал: ошибка при обработке заказа
Без finally: lock занят = true, main смог взять lock = false
С finally: lock занят = false, main смог взять lock = true
```

Шаблон такой.

```java
lock.lock();    // берём lock до try, если lock не получен, освобождать нечего
try {
    // код под lock
} finally {
    lock.unlock();    // освобождаем lock при любом исходе
}
```

---

<a id="l0-fair"></a>

## Nonfair и fair

Режим выбирается при создании lock.

- `new ReentrantLock()` создаёт lock в режиме **nonfair**.
- `new ReentrantLock(true)` создаёт lock в режиме **fair**.

Разница в том, может ли новый поток обогнать очередь.

- В **nonfair** новый поток сразу вызывает `compareAndSetState(0, 1)` и не смотрит на очередь. Если lock как раз освободился, он берёт его раньше ждущих. Это называется **barging**.
- В **fair** новый поток сначала проверяет очередь. Если там кто-то ждёт, он встаёт в конец.

В JDK за режимы отвечают два класса, `NonfairSync` и `FairSync`. Оба наследуют `Sync`.

**Что делает следующий пример.** Три потока T1, T2 и T3 берут lock по три раза каждый. Пока `main` держит lock, потоки выстраиваются в очередь. Потом `main` отпускает lock. Пример повторяется для nonfair и для fair и печатает порядок захватов.

**Что он показывает.** В nonfair один поток берёт lock несколько раз подряд. В fair потоки чередуются.

```java
public static void main(String[] args) throws Exception {
    // Проверяем два режима: сначала nonfair, потом fair
    for (boolean fair : List.of(false, true)) {
        // lock: lock в выбранном режиме
        ReentrantLock lock = new ReentrantLock(fair);
        // order: в каком порядке потоки брали lock, запись идёт только под lock
        List<String> order = new ArrayList<>();
        // threads: три потока, которые будут бороться за lock
        List<Thread> threads = new ArrayList<>();
        // main держит lock, пока три потока выстраиваются в очередь
        lock.lock();
        // name: имя потока T1, T2 или T3
        for (String name : List.of("T1", "T2", "T3")) {
            // thread: поток, который берёт lock три раза подряд
            Thread thread = Thread.ofPlatform().name(name).start(() -> {
                // Три захвата lock одним потоком
                for (int i = 0; i < 3; i++) {
                    // Берём lock
                    lock.lock();
                    try {
                        // Записываем имя потока, который сейчас владеет lock
                        order.add(name);
                    } finally {
                        // Отпускаем lock
                        lock.unlock();
                    }
                }
            });
            // Ждём, пока этот поток встанет в очередь, чтобы очередь была T1, T2, T3
            while (!lock.hasQueuedThread(thread)) {
                Thread.onSpinWait();
            }
            // Запоминаем поток, чтобы потом дождаться его
            threads.add(thread);
        }
        // main отпускает lock, потоки начинают бороться за него
        lock.unlock();
        // Ждём все три потока
        for (Thread thread : threads) {
            thread.join();
        }
        // Печатаем режим и порядок, в котором потоки брали lock
        System.out.println("fair = " + lock.isFair() + ", порядок захвата: " + order);
    }
}
```

Вывод программы:

```text
fair = false, порядок захвата: [T1, T1, T1, T2, T2, T2, T3, T3, T3]
fair = true, порядок захвата: [T1, T2, T3, T1, T2, T3, T1, T2, T3]
```

![Nonfair и fair](images/lesson00-fair-nonfair.png)

*Рис. 6. В nonfair новый поток T4 берёт освободившийся lock и обгоняет очередь. В fair поток T4 видит ждущих и встаёт в конец очереди.*

Метод `tryLock` без аргументов очередь не проверяет даже в режиме fair. Он сразу пробует CAS.

---

<a id="l0-trylock"></a>

## tryLock и lockInterruptibly

Метод `lock` ждёт, пока lock не освободится. Есть варианты, которые так не делают.

- `tryLock`. Пробует взять lock один раз и сразу возвращает `true` или `false`.
- `tryLock(timeout, unit)`. Ждёт не дольше указанного времени.
- `lockInterruptibly`. Ждёт lock, но выходит с `InterruptedException`, если поток прервали методом `interrupt`.

**Что делает следующий пример.** Поток `holder` держит lock 600 мс. Поток `main` пробует взять lock методом `tryLock` и методом `tryLock` с таймаутом 100 мс. Потом поток `waiter` ждёт lock через `lockInterruptibly`, и его прерывают.

**Что он показывает.** Эти методы не заставляют поток ждать бесконечно.

```java
public static void main(String[] args) throws Exception {
    // lock: общий lock
    ReentrantLock lock = new ReentrantLock();
    // holder: поток, который берёт lock и держит его 600 мс
    Thread holder = Thread.ofPlatform().name("holder").start(() -> {
        // holder берёт lock
        lock.lock();
        try {
            // holder ничего не делает 600 мс, но держит lock
            Thread.sleep(600);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            // holder отпускает lock
            lock.unlock();
        }
    });
    // Ждём, пока holder возьмёт lock
    while (!lock.isLocked()) {
        Thread.onSpinWait();
    }
    // tryLock без аргументов пробует взять lock один раз и сразу отвечает
    System.out.println("tryLock сразу: " + lock.tryLock());
    // start: момент начала ожидания, нужен чтобы измерить время
    long start = System.nanoTime();
    // tryLock с таймаутом ждёт не дольше 100 мс
    boolean got = lock.tryLock(100, TimeUnit.MILLISECONDS);
    // waited: сколько миллисекунд мы ждали
    long waited = (System.nanoTime() - start) / 1_000_000;
    System.out.println("tryLock с таймаутом 100 мс: " + got + ", ждали " + waited + " мс");
    // waiter: поток, который ждёт lock так, что его можно прервать
    Thread waiter = Thread.ofPlatform().name("waiter").start(() -> {
        try {
            // lockInterruptibly ждёт lock, но выходит с exception, если поток прервали
            lock.lockInterruptibly();
            // Если lock всё же получен, отпускаем его
            lock.unlock();
        } catch (InterruptedException e) {
            // Поток прервали, пока он ждал
            System.out.println("waiter: ожидание прервано, InterruptedException");
        }
    });
    // Ждём, пока waiter встанет в очередь
    while (!lock.hasQueuedThread(waiter)) {
        Thread.onSpinWait();
    }
    // Печатаем, сколько потоков ждёт до прерывания
    System.out.println("До прерывания в очереди: " + lock.getQueueLength());
    // Прерываем waiter
    waiter.interrupt();
    // Ждём, пока waiter закончит
    waiter.join();
    // Печатаем, сколько потоков ждёт после прерывания
    System.out.println("После прерывания в очереди: " + lock.getQueueLength());
    // Ждём holder
    holder.join();
}
```

Вывод программы:

```text
tryLock сразу: false
tryLock с таймаутом 100 мс: false, ждали 100 мс
До прерывания в очереди: 1
waiter: ожидание прервано, InterruptedException
После прерывания в очереди: 0
```

---

<a id="l0-condition"></a>

## Condition: await и signal

**Condition** позволяет потоку ждать события и при этом не держать lock. Его создаёт метод `lock.newCondition`.

Пример из бизнеса. Поток `consumer` ждёт, пока в списке появится заказ. Поток `main` добавляет заказ и будит `consumer`.

У condition своя очередь ожидания. Она отдельная от очереди lock.

- `await`. Запоминает значение state, отпускает lock целиком и усыпляет поток. Поток попадает в очередь condition.
- `signal`. Переносит самый давний поток из очереди condition в очередь lock. Вызывать его может только владелец lock.
- После `signal` поток ещё спит. Он проснётся, когда владелец вызовет `unlock`.
- Проснувшись, поток берёт lock и возвращает state запомненное значение.

![Condition](images/lesson00-condition.png)

*Рис. 7. Метод await уводит T2 в очередь condition и отпускает lock. Метод signal переносит T2 в очередь lock. После unlock поток T2 берёт lock и возвращает state прежнее значение.*

**Что делает следующий пример.** Поток `consumer` берёт lock два раза и вызывает `await`. Поток `main` добавляет заказ, печатает размеры очередей и вызывает `signal`. Переменная `orders` это список заказов, `notEmpty` это condition «в списке есть заказ».

**Что он показывает.** До `signal` поток ждёт в очереди condition, после `signal` он в очереди lock. Количество взятий lock после `await` снова равно 2.

```java
public static void main(String[] args) throws Exception {
    // lock: общий lock
    ReentrantLock lock = new ReentrantLock();
    // notEmpty: condition с условием "в списке есть заказ", создаётся из lock
    Condition notEmpty = lock.newCondition();
    // orders: список заказов, в начале пустой
    List<String> orders = new ArrayList<>();
    // consumer: поток, который ждёт появления заказа
    Thread consumer = Thread.ofPlatform().name("consumer").start(() -> {
        // consumer берёт lock
        lock.lock();
        // consumer берёт lock второй раз, чтобы было видно, что число запоминается
        lock.lock();
        try {
            // Печатаем, сколько раз consumer взял lock до ожидания
            System.out.println("consumer: взял lock раз до await = " + lock.getHoldCount());
            // Пока заказов нет, ждём
            while (orders.isEmpty()) {
                // await отпускает lock целиком и усыпляет поток до signal
                notEmpty.await();
            }
            // Заказ появился, забираем его и печатаем, сколько раз lock взят теперь
            System.out.println("consumer взял " + orders.remove(0) + ", взял lock раз после await = " + lock.getHoldCount());
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            // Два захвата, поэтому два unlock
            lock.unlock();
            lock.unlock();
        }
    });
    // Ждём, пока consumer заснёт в await
    while (consumer.getState() != Thread.State.WAITING) {
        Thread.onSpinWait();
    }
    // main берёт lock, это возможно, потому что await отпустил его
    lock.lock();
    try {
        // Добавляем заказ
        orders.add("заказ 501");
        // Печатаем, сколько потоков ждёт в очереди condition и в очереди lock
        System.out.println("До signal: в очереди condition " + lock.getWaitQueueLength(notEmpty)
                + ", в очереди lock " + lock.getQueueLength());
        // signal переносит consumer из очереди condition в очередь lock
        notEmpty.signal();
        // Печатаем те же числа после signal и состояние consumer
        System.out.println("После signal: в очереди condition " + lock.getWaitQueueLength(notEmpty)
                + ", в очереди lock " + lock.getQueueLength()
                + ", состояние consumer = " + consumer.getState());
    } finally {
        // main отпускает lock, и consumer просыпается
        lock.unlock();
    }
    // Ждём consumer
    consumer.join();
}
```

Вывод программы:

```text
consumer: взял lock раз до await = 2
До signal: в очереди condition 1, в очереди lock 0
После signal: в очереди condition 0, в очереди lock 1, состояние consumer = WAITING
consumer взял заказ 501, взял lock раз после await = 2
```

---

<a id="l0-virtual"></a>

## ReentrantLock и virtual threads

Сначала термины.

- **virtual thread**. Лёгкий поток Java. Его планирует сама JVM.
- **carrier thread**. Обычный поток, на котором выполняется virtual thread. Его имя в примере `ForkJoinPool-1-worker-1`.
- **unmount**. Момент, когда virtual thread сходит с carrier thread. Carrier thread после этого свободен и может выполнять другой virtual thread.
- **StackChunk**. Объект в куче Java. В нём лежат кадры стека остановленного virtual thread.

Когда virtual thread вызывает `lock` и lock занят, он встаёт в очередь ожидания и вызывает park. Для virtual thread park значит unmount. Его кадры уходят в StackChunk, а carrier thread берёт другую работу. Когда владелец вызывает `unlock`, он будит virtual thread. Планировщик снова даёт ему carrier thread.

**Что делает следующий пример.** Запуск идёт с параметром `-Djdk.virtualThreadScheduler.parallelism=1`. Он оставляет один carrier thread. Обычный поток `holder` держит lock 600 мс. Virtual thread `waiter-vt` пытается взять этот lock и ждёт. Virtual thread `second-vt` в это время выполняет пять шагов с паузой. Переменная `log` печатает время, текущий поток и сообщение.

**Что он показывает.** Пока `waiter-vt` ждёт lock, `second-vt` работает на единственном carrier thread. Значит, ожидание lock не занимает carrier thread.

```java
public static void main(String[] args) throws Exception {
    // start: момент старта, от него считаем время в логе
    long start = System.nanoTime();
    // log: печатает время, текущий поток и сообщение
    Consumer<String> log = text -> System.out.printf("[%4d мс] %-58s | %s%n",
            (System.nanoTime() - start) / 1_000_000, Thread.currentThread(), text);
    // lock: общий lock
    ReentrantLock lock = new ReentrantLock();
    // holder: обычный поток, он берёт lock и держит 600 мс
    Thread holder = Thread.ofPlatform().name("holder").start(() -> {
        // holder берёт lock
        lock.lock();
        try {
            log.accept("holder взял lock и держит 600 мс");
            // holder держит lock, ничего не делая
            Thread.sleep(600);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            // holder отпускает lock
            lock.unlock();
            log.accept("holder отпустил lock");
        }
    });
    // Ждём, пока holder возьмёт lock
    while (!lock.isLocked()) {
        Thread.onSpinWait();
    }
    // waiter: virtual thread, он хочет взять занятый lock
    Thread waiter = Thread.ofVirtual().name("waiter-vt").start(() -> {
        log.accept("до lock.lock()");
        // waiter ждёт, пока holder отпустит lock
        lock.lock();
        try {
            log.accept("после lock.lock(), lock получен");
        } finally {
            // waiter отпускает lock
            lock.unlock();
        }
    });
    // second: другой virtual thread, он показывает, что carrier thread свободен
    Thread second = Thread.ofVirtual().name("second-vt").start(() -> {
        // i: номер шага, всего пять шагов
        for (int i = 1; i <= 5; i++) {
            try {
                // Пауза 100 мс между шагами
                Thread.sleep(100);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            // Печатаем шаг и то, как выглядит waiter снаружи
            log.accept("second-vt шаг " + i + ", waiter-vt снаружи: " + waiter);
        }
    });
    // Ждём, пока waiter встанет в очередь за lock
    while (!lock.hasQueuedThread(waiter)) {
        Thread.onSpinWait();
    }
    System.out.println("Стек waiter-vt во время ожидания, верхние кадры:");
    // stack: кадры стека ждущего virtual thread, первый кадр самый верхний
    StackTraceElement[] stack = waiter.getStackTrace();
    // Печатаем шесть верхних кадров
    for (int i = 0; i < 6; i++) {
        System.out.println("    " + stack[i]);
    }
    // Ждём все три потока
    holder.join();
    waiter.join();
    second.join();
}
```

Вывод программы:

```text
[   2 мс] Thread[#32,holder,5,main]                                  | holder взял lock и держит 600 мс
[   7 мс] VirtualThread[#34,waiter-vt]/runnable@ForkJoinPool-1-worker-1 | до lock.lock()
Стек waiter-vt во время ожидания, верхние кадры:
    java.base/java.lang.VirtualThread.park(VirtualThread.java:765)
    java.base/java.lang.System$1.parkVirtualThread(System.java:2303)
    java.base/java.util.concurrent.locks.LockSupport.park(LockSupport.java:221)
    java.base/java.util.concurrent.locks.AbstractQueuedSynchronizer.acquire(AbstractQueuedSynchronizer.java:790)
    java.base/java.util.concurrent.locks.AbstractQueuedSynchronizer.acquire(AbstractQueuedSynchronizer.java:1031)
    java.base/java.util.concurrent.locks.ReentrantLock$Sync.lock(ReentrantLock.java:154)
[ 111 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-1 | second-vt шаг 1, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/waiting
[ 212 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-1 | second-vt шаг 2, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/waiting
[ 313 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-1 | second-vt шаг 3, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/waiting
[ 414 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-1 | second-vt шаг 4, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/waiting
[ 515 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-1 | second-vt шаг 5, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/waiting
[ 614 мс] Thread[#32,holder,5,main]                                  | holder отпустил lock
[ 614 мс] VirtualThread[#34,waiter-vt]/runnable@ForkJoinPool-1-worker-1 | после lock.lock(), lock получен
```

Что видно.

- Стек `waiter-vt` начинается с `VirtualThread.park`. Дальше в нём есть `LockSupport.park`, `AbstractQueuedSynchronizer.acquire` и `ReentrantLock$Sync.lock`. Это путь вызовов от `lock` до park. На рисунке показаны главные кадры этого пути.
- Пока `waiter-vt` ждёт, его `toString` показывает `waiting` и не показывает carrier thread. Значит, он не смонтирован.
- `second-vt` выполняет шаги на `ForkJoinPool-1-worker-1`.
- После `unlock` поток `waiter-vt` получил lock и продолжил работу.

![Virtual thread ждёт lock](images/lesson00-virtual-thread.png)

*Рис. 8. Virtual thread waiter-vt ждёт lock, его кадры лежат в StackChunk, а carrier thread выполняет second-vt. После unlock поток waiter-vt получает carrier thread снова.*

---

<a id="l0-synchronized"></a>

## Сравнение с synchronized

Ключевое слово `synchronized` тоже защищает участок кода. Оно работает на объекте, который называют **monitor**. В примере monitor это объект `new Object()`.

Что я проверил на JDK 27.

**Что делает первый пример.** Поток входит в `synchronized` дважды подряд. Потом поток падает с exception внутри `synchronized`, а другой поток входит в тот же блок.

**Что он показывает.** `synchronized` тоже reentrant и сам освобождает monitor после exception. Блок `finally` не нужен.

```java
public static void main(String[] args) throws Exception {
    // monitor: объект, на котором работает synchronized
    Object monitor = new Object();
    // Первый вход в synchronized
    synchronized (monitor) {
        // holdsLock показывает, владеет ли текущий поток monitor
        System.out.println("Первый вход: поток владеет monitor = " + Thread.holdsLock(monitor));
        // Тот же поток входит в тот же synchronized повторно
        synchronized (monitor) {
            System.out.println("Повторный вход: поток владеет monitor = " + Thread.holdsLock(monitor));
        }
    }
    // handler: печатает имя потока и причину, когда поток упал с exception
    Thread.UncaughtExceptionHandler handler =
            (thread, error) -> System.out.println(thread.getName() + " упал: " + error.getMessage());
    // badWorker: входит в synchronized и падает с exception внутри
    Thread badWorker = Thread.ofPlatform().name("bad-worker").uncaughtExceptionHandler(handler).start(() -> {
        synchronized (monitor) {
            // Имитируем ошибку при обработке заказа
            throw new IllegalStateException("ошибка при обработке заказа");
        }
    });
    // Ждём, пока badWorker упадёт
    badWorker.join();
    // nextWorker: пробует войти в тот же synchronized после падения badWorker
    Thread nextWorker = Thread.ofPlatform().name("next-worker").start(() -> {
        synchronized (monitor) {
            // Если эта строка напечатана, monitor был освобождён автоматически
            System.out.println("next-worker вошёл в synchronized после exception в bad-worker");
        }
    });
    // Ждём nextWorker
    nextWorker.join();
}
```

Вывод программы:

```text
Первый вход: поток владеет monitor = true
Повторный вход: поток владеет monitor = true
bad-worker упал: ошибка при обработке заказа
next-worker вошёл в synchronized после exception в bad-worker
```

**Что делает второй пример.** Он повторяет пример с virtual thread, но вместо lock использует `synchronized`.

**Что он показывает.** На JDK 27 virtual thread, который ждёт `synchronized`, тоже не держит carrier thread.

```java
public static void main(String[] args) throws Exception {
    // start: момент старта, от него считаем время в логе
    long start = System.nanoTime();
    // log: печатает время, текущий поток и сообщение
    Consumer<String> log = text -> System.out.printf("[%4d мс] %-58s | %s%n",
            (System.nanoTime() - start) / 1_000_000, Thread.currentThread(), text);
    // monitor: объект, на котором работает synchronized
    Object monitor = new Object();
    // holder: обычный поток, он входит в synchronized и держит monitor 600 мс
    Thread holder = Thread.ofPlatform().name("holder").start(() -> {
        // holder входит в synchronized
        synchronized (monitor) {
            try {
                log.accept("holder взял monitor и держит 600 мс");
                // holder держит monitor, ничего не делая
                Thread.sleep(600);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
        log.accept("holder отпустил monitor");
    });
    // Даём holder время войти в synchronized
    Thread.sleep(100);
    // waiter: virtual thread, он хочет войти в занятый synchronized
    Thread waiter = Thread.ofVirtual().name("waiter-vt").start(() -> {
        log.accept("до synchronized");
        // waiter ждёт, пока holder выйдет из synchronized
        synchronized (monitor) {
            log.accept("внутри synchronized, monitor получен");
        }
    });
    // second: другой virtual thread, он показывает, что работа продолжается
    Thread second = Thread.ofVirtual().name("second-vt").start(() -> {
        // i: номер шага, всего пять шагов
        for (int i = 1; i <= 5; i++) {
            try {
                // Пауза 100 мс между шагами
                Thread.sleep(100);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            // Печатаем шаг и то, как выглядит waiter снаружи
            log.accept("second-vt шаг " + i + ", waiter-vt снаружи: " + waiter);
        }
    });
    // Ждём все три потока
    holder.join();
    waiter.join();
    second.join();
}
```

Вывод программы:

```text
[   2 мс] Thread[#32,holder,5,main]                                  | holder взял monitor и держит 600 мс
[ 109 мс] VirtualThread[#34,waiter-vt]/runnable@ForkJoinPool-1-worker-1 | до synchronized
[ 213 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-2 | second-vt шаг 1, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/blocked
[ 314 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-2 | second-vt шаг 2, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/blocked
[ 415 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-2 | second-vt шаг 3, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/blocked
[ 516 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-2 | second-vt шаг 4, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/blocked
[ 612 мс] Thread[#32,holder,5,main]                                  | holder отпустил monitor
[ 612 мс] VirtualThread[#34,waiter-vt]/runnable@ForkJoinPool-1-worker-2 | внутри synchronized, monitor получен
[ 616 мс] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-2 | second-vt шаг 5, waiter-vt снаружи: VirtualThread[#34,waiter-vt]/terminated
```

- Пока `waiter-vt` ждёт monitor, его `toString` показывает `blocked` и не показывает carrier thread.
- `second-vt` в это время выполняет шаги.

Что есть у ReentrantLock по его исходникам.

- Методы `tryLock`, `tryLock` с таймаутом и `lockInterruptibly`.
- Режим fair через `new ReentrantLock(true)`.
- Метод `newCondition`. Из одного lock можно получить несколько condition.
- Методы наблюдения `isLocked`, `getHoldCount`, `getQueueLength` и `hasQueuedThread`.
- Обязанность вызвать `unlock` в `finally` лежит на программисте.

---

<a id="l0-vyvody"></a>

## Тезисные выводы

- ReentrantLock защищает общие данные от **race condition**. Пока один поток держит lock, остальные ждут.
- У lock два поля. State хранит, сколько раз владелец взял lock. Owner хранит самого владельца.
- Взять свободный lock помогает **CAS**. Операция `compareAndSetState(0, 1)` проходит только у одного потока.
- Владелец может взять lock повторно. State растёт, и нужно столько же вызовов `unlock`.
- Остальные потоки встают в очередь ожидания и засыпают. Это **park**.
- Последний `unlock` обнуляет state и будит первого в очереди. Это **unpark**. Lock берёт сам проснувшийся поток.
- `unlock` стоит в `finally`, чтобы lock освобождался и после exception.
- В **nonfair** новый поток может обогнать очередь. В **fair** очередь соблюдается.
- `await` переносит поток в очередь condition, а `signal` возвращает его в очередь lock.
- Virtual thread при ожидании lock делает **unmount**, и carrier thread работает дальше.
