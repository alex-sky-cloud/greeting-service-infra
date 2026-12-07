# Урок 5. Закрепление потока, synchronized и ReentrantLock

После урока вы сможете объяснить, что такое закрепление виртуального потока, и скажете, когда `synchronized` ещё вредит, а когда уже безопасен.

## Теория

Виртуальный поток должен отцепляться от носителя, когда блокируется. Закрепление, по-английски pinning, это ситуация, когда поток не может отцепиться. Он держит носитель, пока блокирован. Тогда носитель простаивает, а другие виртуальные потоки ждут.

Одно закрепление не ломает программу. Но много долгих закреплений убивают масштаб. В худшем случае все носители заняты закреплёнными потоками, и ничто не работает.

До Java 24 главной причиной закрепления был `synchronized`. Поток внутри `synchronized` держал носитель, потому что JVM помнила владельца монитора как платформенный поток. Размонтировать поток значило потерять взаимное исключение.

Начиная с Java 24 это не так. JEP 491 изменил реализацию `synchronized`. Теперь виртуальный поток может отцепиться внутри `synchronized`, при ожидании монитора и в `Object.wait()`.

Проверим это. Проверка идёт в отдельной JVM, где задан ровно один носитель. Четыре виртуальных потока спят по триста миллисекунд, каждый внутри своего `synchronized`. Если потоки закреплены, они спят по очереди, и всё занимает около 1200 миллисекунд. Если не закреплены, они спят вместе, и хватает 300 миллисекунд.

```java
Duration elapsed = SingleCarrierRunner.run("synchronized");

if (Runtime.version().feature() >= 24) {
    // JEP 491: поток отпускает носитель даже внутри synchronized, потоки спят вместе
    assertThat(elapsed).isLessThan(Duration.ofMillis(900));
} else {
    // До Java 24 поток внутри synchronized держит носитель, потоки спят по очереди
    assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1_200));
}
```

![До Java 24 виртуальный поток внутри synchronized закреплён на носителе, с Java 24 он отпускает носитель](images/lesson05-synchronized-pinning.png)

*До Java 24 поток внутри synchronized держал носитель. С Java 24 он отпускает носитель.*


Тест ведёт себя по версии Java. На Java 27 сработает первая ветка. Вторая ветка описывает версии до Java 24. Её проверили вручную на JDK 21, там проба показала около 1200 миллисекунд.

Отдельная JVM нужна потому, что размер планировщика виртуальных потоков задают системные свойства `jdk.virtualThreadScheduler.parallelism` и `jdk.virtualThreadScheduler.maxPoolSize`. Они читаются при старте, и в уже запущенных тестах их не поменять. Помощник `SingleCarrierRunner` запускает программу `PinProbe` из `src/test/resources/lessons/lesson05`.

Ожидание на `ReentrantLock` не закрепляет поток ни в одной версии Java с виртуальными потоками. Поток, который ждёт замок или спит внутри замка, отцепляется от носителя. Та же проба с замком укладывается в триста миллисекунд всегда.

```java
Duration elapsed = SingleCarrierRunner.run("lock");

// Так во всех версиях Java с виртуальными потоками
assertThat(elapsed).isLessThan(Duration.ofMillis(900));
```

![Ожидание на ReentrantLock не закрепляет виртуальный поток ни в одной версии Java](images/lesson05-reentrantlock.png)

*Ожидание на ReentrantLock не закрепляет поток ни в одной версии Java с виртуальными потоками.*


Корректность у обоих способов одинаковая. Сто виртуальных потоков по тысяче раз увеличивают счётчик, и результат точный.

```java
Object monitor = new Object();
runInVirtualThreads(100, 1_000, () -> {
    synchronized (monitor) {
        plainCounter++;
    }
});

assertThat(plainCounter).isEqualTo(100_000L);
```

С замком код длиннее. Замок нужно освобождать в `finally`.

```java
runInVirtualThreads(100, 1_000, () -> {
    counterLock.lock();
    try {
        guardedCounter++;
    } finally {
        counterLock.unlock();
    }
});

assertThat(guardedCounter).isEqualTo(100_000L);
```

У `ReentrantLock` есть возможности, которых нет у `synchronized`. Например, можно ждать замок ограниченное время.

```java
ReentrantLock lock = new ReentrantLock();
lock.lock();
...
acquiredByOther[0] = lock.tryLock(100, TimeUnit.MILLISECONDS);
...
// synchronized так не умеет, потому что ждёт монитор без ограничения по времени
assertThat(acquiredByOther[0]).isFalse();
```

Какой способ выбирать? JEP 491 даёт совет. Пишите `synchronized`, пока его хватает, потому что с ним проще и меньше ошибок. Берите `ReentrantLock`, когда нужна гибкость, например таймаут, прерываемое ожидание или условия. В любом случае не выполняйте блокирующие операции под замком, если можно обойтись.

Если проект работает на Java от 21 до 23, поступайте осторожнее. Блокирующий вызов внутри `synchronized` закрепляет поток. Там лучше заменить `synchronized` на `ReentrantLock`. Проект loom-aggregator работает на Java 27, поэтому для него эта замена не обязательна.

Закрепление не исчезло совсем. По тексту JEP 491 остаются случаи, не связанные с `synchronized`. Поток закреплён, если он вызвал `native` метод или внешнюю функцию, а та вернулась в Java и там заблокировалась. Поток закреплён при блокировке внутри статического инициализатора класса и при ожидании инициализации класса другим потоком.

Диагностика тоже изменилась. Событие JFR `jdk.VirtualThreadPinned` осталось и показывает причину закрепления. Системное свойство `jdk.tracePinnedThreads` из Java 21 в Java 24 убрали, и его значение больше ни на что не влияет.

## Ссылки

- [JEP 491, Synchronize Virtual Threads without Pinning, Java 24](https://openjdk.org/jeps/491)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle, раздел о планировании и закреплении](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса ReentrantLock](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/locks/ReentrantLock.html)

## Пример в тестах

Примеры лежат в классе `Lesson05ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson05/examples/Lesson05ExamplesTest.java`.

Тесты идут в порядке теории. Это `synchronizedPinsOnlyBeforeJava24`, `reentrantLockNeverPinsOnSingleCarrier`, `synchronizedKeepsCounterCorrectInVirtualThreads`, `reentrantLockKeepsCounterCorrectInVirtualThreads` и `reentrantLockCanGiveUpWaiting`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson05.examples.Lesson05ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Два теста с отдельной JVM идут чуть дольше остальных.

## Задание

Нужно написать класс `LockedCounter`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson05/LockedCounter.java`.

В классе должно быть поле типа `ReentrantLock`. Методы со словом `synchronized` в классе не нужны.

Метод `incrementWithSlowStep` берёт замок, спит заданное время, увеличивает счётчик на единицу и отпускает замок.

Метод `tryIncrement` ждёт замок не дольше заданного времени. Если замок получен, он увеличивает счётчик и возвращает `true`. Если время вышло, он возвращает `false` и счётчик не меняет.

Метод `holdLock` берёт замок, выполняет переданный код и отпускает замок. Тест использует его, чтобы удержать замок и проверить `tryIncrement`.

Метод `value` возвращает значение счётчика.

Тест задания называется `Lesson05ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson05/Lesson05ExerciseTest.java`. Кроме поведения, он смотрит через рефлексию, что в классе есть поле `ReentrantLock` и нет методов `synchronized`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson05.Lesson05ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson05ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все три теста зелёные.
