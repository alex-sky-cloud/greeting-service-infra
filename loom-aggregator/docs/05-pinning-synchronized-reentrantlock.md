# Урок 5. **pinning**, `synchronized` и `ReentrantLock`

После урока вы сможете объяснить, что такое **pinning** у **virtual thread**. Вы также сможете сказать, когда `synchronized` ещё вредит **virtual threads**, а когда уже безопасен.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson05-teoriya)
  - [Что такое pinning](#lesson05-chto-takoe-pinning)
  - [pinning и maxPoolSize](#lesson05-pinning-i-maxpoolsize)
  - [synchronized до Java 24](#lesson05-synchronized-do-java-24)
  - [Проверка на одном carrier thread](#lesson05-proverka-na-odnom-carrier-thread)
  - [ReentrantLock не вызывает pinning](#lesson05-reentrantlock-ne-vyzyvaet-pinning)
  - [Корректность счётчика](#lesson05-korrektnost-schetchika)
  - [Гибкость ReentrantLock](#lesson05-gibkost-reentrantlock)
  - [Какой способ выбирать](#lesson05-kakoy-sposob-vybirat)
  - [Оставшиеся случаи pinning](#lesson05-ostavshiesya-sluchai-pinning)
- [Выводы](#lesson05-vyvody)
- [Ссылки](#lesson05-ssylki)
- [Пример в тестах](#lesson05-primer-v-testakh)
- [Задание](#lesson05-zadanie)
  - [Ситуация](#lesson05-zadanie-situatsiya)
  - [Что нужно написать](#lesson05-zadanie-chto-napisat)
  - [Как проверить](#lesson05-zadanie-kak-proverit)
  - [Подсказка](#lesson05-zadanie-podskazka)

<a id="lesson05-teoriya"></a>
## Теория

<a id="lesson05-chto-takoe-pinning"></a>
### Что такое **pinning**

Когда **virtual thread** входит в **blocking**, он должен выполнить **unmount** и освободить **carrier thread**. Иногда **virtual thread** не может этого сделать.

**pinning** это ситуация, когда **virtual thread** не может выполнить **unmount** во время **blocking**.

- Такой поток держит свой **carrier thread**, пока находится в **blocking**.
- **carrier thread** в это время простаивает.
- Другие **virtual threads** ждут свободный **carrier thread**.

Один короткий случай **pinning** не ломает программу. Но много долгих случаев **pinning** убивают масштаб. В худшем случае все **carrier threads** заняты потоками в состоянии **pinning**, и ни один другой **virtual thread** не может работать.

В исходниках JDK 27 **pinning** обрабатывает метод `park()` класса `java.lang.VirtualThread`. Метод пытается выполнить **unmount** через `yieldContinuation()`. Если это не удалось, метод вызывает `parkOnCarrierThread`, и ожидание идёт прямо на **carrier thread**.

<a id="lesson05-pinning-i-maxpoolsize"></a>
### **pinning** и **maxPoolSize**

Урок 1 показал, что **maxPoolSize** задаёт потолок для **carrier threads**.

- **scheduler** может создать дополнительный **carrier thread**, когда текущий **carrier thread** заблокирован. Так он компенсирует потерю.
- При **pinning** **scheduler** такой компенсации не делает. Об этом говорит JEP 444: «The scheduler does not compensate for pinning by expanding its parallelism».
- Поэтому каждый **virtual thread** в **pinning** выключает один **carrier thread** из работы. Это видно в пробе на одном **carrier thread** ниже.

![Блокировка без pinning: scheduler добавляет замещающий carrier thread, не больше maxPoolSize. Pinning: замены нет, очередь virtual threads стоит](images/lesson05-pinning-no-compensation.png)

*Когда **virtual thread** блокирует **carrier thread** без **pinning**, например в файловом вводе-выводе, **scheduler** добавляет замещающий **carrier thread**, но не больше `maxPoolSize`. При **pinning** замены нет, и очередь **virtual threads** стоит. JEP 444: «The scheduler does not compensate for pinning by expanding its parallelism».*

<a id="lesson05-synchronized-do-java-24"></a>
### `synchronized` до Java 24

До Java 24 главной причиной **pinning** был `synchronized`. Поток внутри `synchronized` держал **carrier thread**. Причина в том, что JVM запоминала владельцем **monitor** **platform thread**, то есть **carrier thread**. Если бы **virtual thread** выполнил **unmount** в этот момент, взаимное исключение потерялось бы.

Начиная с Java 24 это не так. JEP 491 изменил реализацию `synchronized` в JVM.

- Теперь **virtual thread** может выполнить **unmount** внутри `synchronized`.
- Он также может выполнить **unmount**, пока ждёт свободный **monitor**.
- Он также может выполнить **unmount** внутри `Object.wait()`.

Реализация **monitor** лежит не в классах Java, а в коде JVM HotSpot на C++. Поэтому в архиве исходников `src.zip` её нет, и IntelliJ IDEA её не откроет.

<a id="lesson05-proverka-na-odnom-carrier-thread"></a>
### Проверка на одном **carrier thread**

Проверим это поведение. Проверка идёт в отдельной JVM, где задан ровно один **carrier thread**. Четыре **virtual threads** спят по триста миллисекунд, и каждый спит внутри своего блока `synchronized`.

- Если потоки находятся в состоянии **pinning**, они спят по очереди, и проба занимает около 1200 миллисекунд.
- Если **pinning** нет, потоки спят одновременно, и пробе хватает 300 миллисекунд.

```java
public static void main(String[] args) throws InterruptedException {
    Object[] monitors = new Object[4];
    List<Thread> threads = new ArrayList<>();
    long startedAt = System.nanoTime();
    for (int index = 0; index < 4; index++) {
        monitors[index] = new Object();
        Object monitor = monitors[index];
        threads.add(Thread.ofVirtual().start(() -> {
            synchronized (monitor) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }));
    }
    for (Thread thread : threads) {
        thread.join();
    }
    Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

    System.out.println("версия Java: " + Runtime.version().feature());
    System.out.println("время четырёх потоков, мс: " + elapsed.toMillis());
}
```

Вывод:

```text
версия Java: 27
время четырёх потоков, мс: 313
```

Время зависит от машины.

![До Java 24 virtual thread внутри synchronized находится в pinning на carrier thread, с Java 24 он освобождает carrier thread](images/lesson05-synchronized-pinning.png)

*До Java 24 **virtual thread** внутри `synchronized` держал **carrier thread**. С Java 24 он освобождает **carrier thread**.*

Тест проверяет поведение в зависимости от версии Java. На Java 27 сработает первая ветка. Вторая ветка описывает версии до Java 24. Её проверили вручную на JDK 21, и там проба показала около 1200 миллисекунд.

Отдельная JVM нужна по следующей причине. Размер **scheduler** для **virtual threads** задают системные свойства `jdk.virtualThreadScheduler.parallelism` и `jdk.virtualThreadScheduler.maxPoolSize`. Их читает метод `createDefaultScheduler()` класса `java.lang.VirtualThread` один раз при создании **scheduler**. Поэтому в уже запущенной JVM с тестами их не поменять.

Отдельную JVM запускает помощник `SingleCarrierRunner`. Он запускает программу `PinProbe` из папки `src/test/java/ru/interview/loom/lessons/lesson05/examples`.

Итак, мы проверили `synchronized` на одном **carrier thread**. Системные свойства `jdk.virtualThreadScheduler.parallelism` и `jdk.virtualThreadScheduler.maxPoolSize` оставили один **carrier thread**, а время пробы показало, есть ли **pinning**.

<a id="lesson05-reentrantlock-ne-vyzyvaet-pinning"></a>
### `ReentrantLock` не вызывает **pinning**

Класс `ReentrantLock` объявлен в пакете `java.util.concurrent.locks` и существует с Java 5. Javadoc описывает его так: «A reentrant mutual exclusion Lock with the same basic behavior and semantics as the implicit monitor lock accessed using synchronized methods and statements, but with extended capabilities».

Ожидание на `ReentrantLock` не вызывает **pinning** ни в одной версии Java с **virtual threads**. Поток, который ждёт **lock** или спит внутри **lock**, выполняет **unmount**. Поэтому та же проба с **lock** всегда укладывается в триста миллисекунд.

Почему `synchronized` и `ReentrantLock` ведут себя по-разному, видно из того, как они устроены.

- `synchronized` это встроенный **monitor** JVM. Его реализует сама JVM в нативном коде, а не библиотека Java.
- До Java 24 JVM записывала владельцем **monitor** **carrier thread**. Запись о захвате лежала на стеке этого **carrier thread**.
- Поэтому JVM не могла выполнить **unmount** потока внутри `synchronized`. Иначе **monitor** остался бы у **carrier thread**, а тот начал бы выполнять другой **virtual thread**.
- `ReentrantLock` это обычный Java-код из пакета `java.util.concurrent.locks`.
- Владельцем **lock** он запоминает сам объект **virtual thread**, а не **carrier thread**. Для этого вложенный класс `ReentrantLock.Sync` вызывает `setExclusiveOwnerThread(current)`, где `current` это результат `Thread.currentThread()`.
- Ждёт он через `LockSupport.park()`. Для **virtual thread** вызов `park()` означает **unmount**, и **carrier thread** освобождается.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `lock` в выражении `lock.lock()` и нажми `Ctrl+B`. IDEA откроет класс `ReentrantLock`. Ожидание в очереди лежит в классе `AbstractQueuedSynchronizer` того же пакета.

Пример повторяет пробу с четырьмя потоками, но вместо `synchronized` использует `ReentrantLock`.

```java
public static void main(String[] args) throws InterruptedException {
    List<Thread> threads = new ArrayList<>();
    long startedAt = System.nanoTime();
    for (int index = 0; index < 4; index++) {
        ReentrantLock lock = new ReentrantLock();
        threads.add(Thread.ofVirtual().start(() -> {
            lock.lock();
            try {
                Thread.sleep(300);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                lock.unlock();
            }
        }));
    }
    for (Thread thread : threads) {
        thread.join();
    }
    Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

    System.out.println("время четырёх потоков с ReentrantLock, мс: " + elapsed.toMillis());
}
```

Вывод:

```text
время четырёх потоков с ReentrantLock, мс: 314
```

Время зависит от машины.

![Ожидание на ReentrantLock не вызывает pinning у virtual thread ни в одной версии Java](images/lesson05-reentrantlock.png)

*Ожидание на `ReentrantLock` не вызывает **pinning** ни в одной версии Java с **virtual threads**.*

Итак, мы заменили `synchronized` на класс `ReentrantLock` из пакета `java.util.concurrent.locks`. Он запоминает владельцем сам **virtual thread** и ждёт через `LockSupport.park()`, поэтому **pinning** не возникает.

<a id="lesson05-korrektnost-schetchika"></a>
### Корректность счётчика

Оба способа дают одинаковую корректность. Пример запускает сто **virtual threads**, и каждый увеличивает счётчик тысячу раз. Результат должен быть точным.

Первый пример защищает счётчик блоком `synchronized`.

```java
public static void main(String[] args) throws InterruptedException {
    Object monitor = new Object();
    long[] plainCounter = new long[1];
    List<Thread> threads = new ArrayList<>();
    for (int threadIndex = 0; threadIndex < 100; threadIndex++) {
        threads.add(Thread.ofVirtual().start(() -> {
            for (int step = 0; step < 1_000; step++) {
                synchronized (monitor) {
                    plainCounter[0]++;
                }
            }
        }));
    }
    for (Thread thread : threads) {
        thread.join();
    }

    System.out.println("счётчик с synchronized: " + plainCounter[0]);
}
```

Вывод:

```text
счётчик с synchronized: 100000
```

Второй пример защищает счётчик через `ReentrantLock`. С **lock** код длиннее, потому что **lock** нужно освобождать самому в блоке `finally`.

- Метод `lock()` берёт **lock**. Javadoc описывает его так: «Acquires the lock if it is not held by another thread and returns immediately, setting the lock hold count to one».
- Метод `unlock()` отпускает **lock**. Javadoc говорит: «If the current thread is not the holder of this lock then IllegalMonitorStateException is thrown».

```java
public static void main(String[] args) throws InterruptedException {
    ReentrantLock counterLock = new ReentrantLock();
    long[] guardedCounter = new long[1];
    List<Thread> threads = new ArrayList<>();
    for (int threadIndex = 0; threadIndex < 100; threadIndex++) {
        threads.add(Thread.ofVirtual().start(() -> {
            for (int step = 0; step < 1_000; step++) {
                counterLock.lock();
                try {
                    guardedCounter[0]++;
                } finally {
                    counterLock.unlock();
                }
            }
        }));
    }
    for (Thread thread : threads) {
        thread.join();
    }

    System.out.println("счётчик с ReentrantLock: " + guardedCounter[0]);
}
```

Вывод:

```text
счётчик с ReentrantLock: 100000
```

Итак, мы получили точный счётчик двумя способами. В первом примере работал блок `synchronized`, а во втором методы `lock()` и `unlock()` класса `ReentrantLock`.

![Без lock два virtual threads читают count = 5 и оба пишут 6, одно увеличение потеряно. С lock увеличения идут по очереди, итог 7](images/lesson05-lost-update.png)

*Без **lock** два **virtual threads** читают `count = 5`, оба пишут `6`, и одно увеличение теряется. С **lock** увеличения идут по очереди, и итог равен `7`.*

<a id="lesson05-gibkost-reentrantlock"></a>
### Гибкость `ReentrantLock`

У `ReentrantLock` есть возможности, которых нет у `synchronized`. Например, **lock** можно ждать ограниченное время.

Для этого есть метод `tryLock(long timeout, TimeUnit unit)` класса `ReentrantLock`. Javadoc описывает его так: «Acquires the lock if it is not held by another thread within the given waiting time and the current thread has not been interrupted».

- Если **lock** получен, метод возвращает `true`.
- Если время вышло, метод возвращает `false`.
- `synchronized` так не умеет, потому что ждёт **monitor** без ограничения по времени.

Пример держит **lock** в основном потоке. Другой поток пробует получить **lock** за сто миллисекунд.

```java
public static void main(String[] args) throws InterruptedException {
    ReentrantLock lock = new ReentrantLock();
    lock.lock();

    AtomicBoolean acquiredByOther = new AtomicBoolean();
    Thread other = Thread.ofPlatform().start(() -> {
        try {
            acquiredByOther.set(lock.tryLock(100, TimeUnit.MILLISECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    });
    other.join();
    lock.unlock();

    // synchronized так не умеет, потому что ждёт монитор без ограничения по времени
    System.out.println("другой поток получил lock за 100 мс: " + acquiredByOther.get());
}
```

Вывод:

```text
другой поток получил lock за 100 мс: false
```

Итак, мы ограничили ожидание **lock** методом `tryLock(long timeout, TimeUnit unit)` класса `ReentrantLock`. Метод вернул `false`, потому что **lock** был занят всё время ожидания.

<a id="lesson05-kakoy-sposob-vybirat"></a>
### Какой способ выбирать

Какой способ выбирать, подсказывает JEP 491.

- Пишите `synchronized`, пока его хватает, потому что с ним код проще и ошибок меньше.
- Берите `ReentrantLock`, когда нужна гибкость, например **timeout**, ожидание с **interrupt** или условия.
- В любом случае не выполняйте **blocking** операции под **lock**, если без них можно обойтись.

Если проект работает на Java от 21 до 23, поступайте осторожнее. На этих версиях **blocking** вызов внутри `synchronized` вызывает **pinning**. Поэтому там лучше заменить `synchronized` на `ReentrantLock`. Проект loom-aggregator работает на Java 27, поэтому для него эта замена не обязательна.

<a id="lesson05-ostavshiesya-sluchai-pinning"></a>
### Оставшиеся случаи **pinning**

**pinning** не исчезло совсем. По тексту JEP 491 остаются случаи, которые не связаны с `synchronized`.

- Поток находится в **pinning**, если он вызвал `native` метод или внешнюю функцию, а та вернулась в Java и там вошла в **blocking**.
- Поток находится в **pinning** при **blocking** внутри статического инициализатора класса.
- Поток находится в **pinning**, когда ждёт, пока другой поток закончит инициализацию класса.

Это видно и в исходниках JDK 27. Перечисление `Continuation.Pinned` из пакета `jdk.internal.vm` описывает причины, по которым **unmount** невозможен. В JDK 27 в нём три значения: `NATIVE`, `CRITICAL_SECTION` и `EXCEPTION`.

Диагностика тоже изменилась.

- Событие JFR `jdk.VirtualThreadPinned` осталось и показывает причину **pinning**.
- Системное свойство `jdk.tracePinnedThreads` из Java 21 в Java 24 убрали, и его значение больше ни на что не влияет.

[↑ К оглавлению](#toc)

<a id="lesson05-vyvody"></a>
## Выводы

- **pinning** это ситуация, когда **virtual thread** не может выполнить **unmount** и держит **carrier thread**.
- **scheduler** не компенсирует **pinning** дополнительными **carrier threads**.
- До Java 24 `synchronized` был главной причиной **pinning**. С Java 24 это исправил JEP 491.
- `ReentrantLock` не вызывает **pinning** ни в одной версии Java с **virtual threads**.
- Пока хватает обычного взаимного исключения, берите `synchronized`. `ReentrantLock` нужен, когда требуется гибкость.
- На Java от 21 до 23 **blocking** внутри `synchronized` по-прежнему вызывает **pinning**. Случаи с `native` кодом и инициализацией класса остаются и в новых версиях.

[↑ К оглавлению](#toc)

<a id="lesson05-ssylki"></a>
## Ссылки

- [JEP 491, Synchronize Virtual Threads without Pinning, Java 24](https://openjdk.org/jeps/491)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle, раздел о scheduler и pinning](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса ReentrantLock](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/locks/ReentrantLock.html)

[↑ К оглавлению](#toc)

<a id="lesson05-primer-v-testakh"></a>
## Пример в тестах

Примеры этого урока лежат в классе `Lesson05ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson05/examples/Lesson05ExamplesTest.java`.

Тесты идут в том же порядке, что и разделы теории. Это `synchronizedPinsOnlyBeforeJava24`, `reentrantLockNeverPinsOnSingleCarrier`, `synchronizedKeepsCounterCorrectInVirtualThreads`, `reentrantLockKeepsCounterCorrectInVirtualThreads` и `reentrantLockCanGiveUpWaiting`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson05.examples.Lesson05ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Два теста с отдельной JVM идут чуть дольше остальных.

[↑ К оглавлению](#toc)

<a id="lesson05-zadanie"></a>
## Задание

<a id="lesson05-zadanie-situatsiya"></a>
### Ситуация

Урок 5 показал две вещи.

- До Java 24 `synchronized` вызывает **pinning**, а `ReentrantLock` не вызывает.
- У `ReentrantLock` есть гибкость, которой нет у `synchronized`. Например, **lock** можно ждать ограниченное время.

В задании вы пишете счётчик на `ReentrantLock`. К нему вы добавляете два класса.

- Первый класс увеличивает счётчик, но ждёт **lock** ограниченное время.
- Второй класс удерживает **lock**, чтобы тест мог проверить первый класс.

<a id="lesson05-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать три класса. Все три класса лежат в папке `src/main/java/ru/interview/loom/lessons/lesson05/`. Пакет у всех классов `ru.interview.loom.lessons.lesson05`. Начните с `LockedCounter`, потому что два других класса работают с его **lock**.

Класс `LockedCounter` хранит счётчик. В классе должно быть поле типа `ReentrantLock`. Методы со словом `synchronized` в классе не нужны. В классе три метода.

- `public void incrementWithSlowStep(Duration slowStep) throws InterruptedException` берёт **lock**, спит `slowStep`, увеличивает счётчик на единицу и отпускает **lock**. Сон под **lock** изображает медленный шаг работы.
- `ReentrantLock lock()` возвращает **lock** этого счётчика. Метод объявлен без слова `public`, потому что им пользуются только классы того же пакета. Метод должен всегда возвращать один и тот же объект.
- `public long value()` возвращает значение счётчика.

Класс `TimedCounterIncrement` увеличивает счётчик с ограниченным ожиданием. Конструктор `TimedCounterIncrement(LockedCounter counter)` в заготовке уже есть. Метод `public boolean tryIncrement(Duration maxWait) throws InterruptedException` ждёт **lock** счётчика не дольше `maxWait`.

- Если **lock** получен, метод увеличивает счётчик на единицу, отпускает **lock** и возвращает `true`.
- Если время вышло, метод возвращает `false` и счётчик не меняет.

В `LockedCounter` нет метода, который просто увеличивает счётчик. Поэтому есть два пути.

- Первый путь: вызвать `incrementWithSlowStep` с нулевой паузой. `ReentrantLock` позволяет тому же потоку взять **lock** ещё раз.
- Второй путь: добавить в `LockedCounter` свой метод увеличения.

Класс `CounterLockHolder` удерживает **lock**. Конструктор `CounterLockHolder(LockedCounter counter)` в заготовке уже есть. Метод `public void holdLock(Runnable whileHolding)` берёт **lock** счётчика, выполняет `whileHolding` и отпускает **lock**. Тест использует этот метод, чтобы один поток держал **lock**, пока другой поток вызывает `tryIncrement`.

Другие классы и тесты менять не нужно.

<a id="lesson05-zadanie-kak-proverit"></a>
### Как проверить

Тесты находятся в двух классах. Оба класса лежат в папке `src/test/java/ru/interview/loom/lessons/lesson05/`.

- `Lesson05ExerciseTest` проверяет `LockedCounter`.
  - В первой проверке сто **virtual threads** вызывают `incrementWithSlowStep` с паузой пять миллисекунд. Значение счётчика должно стать `100`.
  - Во второй проверке тест через рефлексию смотрит, что в классе есть поле `ReentrantLock` и нет методов `synchronized`.
- `Lesson05TryIncrementExerciseTest` проверяет `TimedCounterIncrement` и `CounterLockHolder` вместе.
  - Один **virtual thread** удерживает **lock** через `holdLock`.
  - Пока **lock** занят, `tryIncrement` с ожиданием пятьдесят миллисекунд должен вернуть `false`.
  - Когда **lock** отпущен, `tryIncrement` с ожиданием пятьсот миллисекунд должен вернуть `true`. Значение счётчика после этого равно `1`.

Пока заготовки не написаны, тесты падают. Это нормально.

Запуск всех тестов задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson05.*ExerciseTest"
```

Запуск одного теста задания.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson05.Lesson05ExerciseTest"
```

В IntelliJ IDEA откройте нужный класс теста и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все три теста зелёные.

<a id="lesson05-zadanie-podskazka"></a>
### Подсказка

Нужные приёмы показаны в теории этого урока. Смотрите разделы «Корректность счётчика» и «Гибкость `ReentrantLock`».

Отпускайте **lock** в блоке `finally`. Если `tryLock` вернул `false`, **lock** не получен, и вызывать `unlock` нельзя.

[↑ К оглавлению](#toc)
