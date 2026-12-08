# Урок 5. **pinning**, `synchronized` и `ReentrantLock`

После урока вы сможете объяснить, что такое **pinning** у **virtual thread**, и скажете, когда `synchronized` ещё вредит, а когда уже безопасен.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson05-teoriya)
  - [Что такое pinning](#lesson05-chto-takoe-pinning)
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

<a id="lesson05-teoriya"></a>
## Теория

<a id="lesson05-chto-takoe-pinning"></a>
### Что такое **pinning**

**virtual thread** должен выполнять **unmount**, когда оказывается в **blocking**. **pinning** это ситуация, когда поток не может выполнить **unmount**. Он держит **carrier thread**, пока находится в **blocking**. Тогда **carrier thread** простаивает, а другие **virtual threads** ждут.

Один случай **pinning** не ломает программу. Но много долгих случаев **pinning** убивают масштаб. В худшем случае все **carrier threads** заняты потоками в состоянии **pinning**, и ничто не работает.

<a id="lesson05-synchronized-do-java-24"></a>
### `synchronized` до Java 24

До Java 24 главной причиной **pinning** был `synchronized`. Поток внутри `synchronized` держал **carrier thread**, потому что JVM помнила владельца **monitor** как **platform thread**. **unmount** в этот момент значил бы потерять взаимное исключение.

Начиная с Java 24 это не так. JEP 491 изменил реализацию `synchronized`. Теперь **virtual thread** может выполнить **unmount** внутри `synchronized`, при ожидании **monitor** и в `Object.wait()`.

<a id="lesson05-proverka-na-odnom-carrier-thread"></a>
### Проверка на одном **carrier thread**

Проверим это. Проверка идёт в отдельной JVM, где задан ровно один **carrier thread**. Четыре **virtual threads** спят по триста миллисекунд, каждый внутри своего `synchronized`.

- Если потоки в состоянии **pinning**, они спят по очереди, и всё занимает около 1200 миллисекунд.
- Если **pinning** нет, они спят вместе, и хватает 300 миллисекунд.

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

*До Java 24 поток внутри `synchronized` держал **carrier thread**. С Java 24 он освобождает **carrier thread**.*

Тест ведёт себя по версии Java. На Java 27 сработает первая ветка. Вторая ветка описывает версии до Java 24. Её проверили вручную на JDK 21, там проба показала около 1200 миллисекунд.

Отдельная JVM нужна потому, что размер **scheduler** для **virtual threads** задают системные свойства `jdk.virtualThreadScheduler.parallelism` и `jdk.virtualThreadScheduler.maxPoolSize`. Они читаются при старте, и в уже запущенных тестах их не поменять. Помощник `SingleCarrierRunner` запускает программу `PinProbe` из `src/test/resources/lessons/lesson05`.

<a id="lesson05-reentrantlock-ne-vyzyvaet-pinning"></a>
### `ReentrantLock` не вызывает **pinning**

Ожидание на `ReentrantLock` не вызывает **pinning** ни в одной версии Java с **virtual threads**. Поток, который ждёт **lock** или спит внутри **lock**, выполняет **unmount**. Та же проба с **lock** укладывается в триста миллисекунд всегда.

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

<a id="lesson05-korrektnost-schetchika"></a>
### Корректность счётчика

Корректность у обоих способов одинаковая. Сто **virtual threads** по тысяче раз увеличивают счётчик, и результат точный.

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

С **lock** код длиннее. **lock** нужно освобождать в `finally`.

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

<a id="lesson05-gibkost-reentrantlock"></a>
### Гибкость `ReentrantLock`

У `ReentrantLock` есть возможности, которых нет у `synchronized`. Например, можно ждать **lock** ограниченное время.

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

<a id="lesson05-kakoy-sposob-vybirat"></a>
### Какой способ выбирать

Какой способ выбирать? JEP 491 даёт совет.

- Пишите `synchronized`, пока его хватает, потому что с ним проще и меньше ошибок.
- Берите `ReentrantLock`, когда нужна гибкость, например **timeout**, ожидание с **interrupt** или условия.
- В любом случае не выполняйте **blocking** операции под **lock**, если можно обойтись.

Если проект работает на Java от 21 до 23, поступайте осторожнее. **blocking** вызов внутри `synchronized` вызывает **pinning**. Там лучше заменить `synchronized` на `ReentrantLock`. Проект loom-aggregator работает на Java 27, поэтому для него эта замена не обязательна.

<a id="lesson05-ostavshiesya-sluchai-pinning"></a>
### Оставшиеся случаи **pinning**

**pinning** не исчезло совсем. По тексту JEP 491 остаются случаи, не связанные с `synchronized`.

- Поток находится в **pinning**, если он вызвал `native` метод или внешнюю функцию, а та вернулась в Java и там вошла в **blocking**.
- Поток находится в **pinning** при **blocking** внутри статического инициализатора класса и при ожидании инициализации класса другим потоком.

Диагностика тоже изменилась.

- Событие JFR `jdk.VirtualThreadPinned` осталось и показывает причину **pinning**.
- Системное свойство `jdk.tracePinnedThreads` из Java 21 в Java 24 убрали, и его значение больше ни на что не влияет.

[↑ К оглавлению](#toc)

<a id="lesson05-vyvody"></a>
## Выводы

- **pinning** это ситуация, когда **virtual thread** не может выполнить **unmount** и держит **carrier thread**.
- До Java 24 `synchronized` был главной причиной **pinning**. С Java 24 это исправил JEP 491.
- `ReentrantLock` не вызывает **pinning** ни в одной версии Java с **virtual threads**.
- Пока хватает обычного взаимного исключения, берите `synchronized`. `ReentrantLock` нужен, когда требуется гибкость.
- На Java от 21 до 23 **blocking** внутри `synchronized` по-прежнему вызывает **pinning**. Случаи с `native` кодом и инициализацией класса остаются и дальше.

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

Примеры лежат в классе `Lesson05ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson05/examples/Lesson05ExamplesTest.java`.

Тесты идут в порядке теории. Это `synchronizedPinsOnlyBeforeJava24`, `reentrantLockNeverPinsOnSingleCarrier`, `synchronizedKeepsCounterCorrectInVirtualThreads`, `reentrantLockKeepsCounterCorrectInVirtualThreads` и `reentrantLockCanGiveUpWaiting`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson05.examples.Lesson05ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Два теста с отдельной JVM идут чуть дольше остальных.

[↑ К оглавлению](#toc)

<a id="lesson05-zadanie"></a>
## Задание

Нужно написать класс `LockedCounter`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson05/LockedCounter.java`.

В классе должно быть поле типа `ReentrantLock`. Методы со словом `synchronized` в классе не нужны.

Метод `incrementWithSlowStep` берёт **lock**, спит заданное время, увеличивает счётчик на единицу и отпускает **lock**.

Метод `tryIncrement` ждёт **lock** не дольше заданного времени. Если **lock** получен, он увеличивает счётчик и возвращает `true`. Если время вышло, он возвращает `false` и счётчик не меняет.

Метод `holdLock` берёт **lock**, выполняет переданный код и отпускает **lock**. Тест использует его, чтобы удержать **lock** и проверить `tryIncrement`.

Метод `value` возвращает значение счётчика.

Тест задания называется `Lesson05ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson05/Lesson05ExerciseTest.java`. Кроме поведения, он смотрит через рефлексию, что в классе есть поле `ReentrantLock` и нет методов `synchronized`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson05.Lesson05ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson05ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все три теста зелёные.

[↑ К оглавлению](#toc)
