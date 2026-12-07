# Урок 1. Виртуальный и платформенный поток

После урока вы сможете объяснить, чем виртуальный поток отличается от платформенного. Вы узнаете, что такое носитель и что значит смонтировать и размонтировать поток.

## Теория

Поток в Java это объект класса `Thread`. Потоки бывают двух видов. Это платформенные и виртуальные потоки.

Платформенный поток это тонкая обёртка над потоком операционной системы. Он занимает свой поток ОС на всё время жизни. Поэтому платформенных потоков не может быть больше, чем потоков ОС.

Виртуальный поток тоже объект `Thread`. Он не привязан к потоку ОС. Узнать вид потока можно методом `isVirtual()`.

```java
AtomicBoolean seenVirtual = new AtomicBoolean();
Thread thread = Thread.ofVirtual().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
thread.join();

assertThat(seenVirtual).isTrue();
```

![Виртуальный поток это объект Thread, который не привязан к потоку ОС](images/lesson01-virtual-thread.png)

*Виртуальный поток живёт в JVM и не держит поток ОС постоянно.*


Платформенный поток отвечает на тот же вопрос иначе.

```java
AtomicBoolean seenVirtual = new AtomicBoolean(true);
Thread thread = Thread.ofPlatform().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
thread.join();

assertThat(seenVirtual).isFalse();
```

![Платформенный поток это тонкая обёртка над потоком ОС и занимает его на всё время жизни](images/lesson01-platform-thread.png)

*Платформенный поток занимает свой поток ОС на всё время жизни.*


Виртуальный поток всегда демон. Это значит, что JVM не ждёт его при выходе. Изменить это нельзя.

```java
Thread thread = Thread.ofVirtual().unstarted(() -> { });

assertThat(thread.isDaemon()).isTrue();
assertThatThrownBy(() -> thread.setDaemon(false)).isInstanceOf(IllegalArgumentException.class);
```

У виртуального потока по умолчанию пустое имя. Имя можно задать при создании, это покажет урок 2.

```java
Thread thread = Thread.ofVirtual().unstarted(() -> { });

assertThat(thread.getName()).isEmpty();
```

Код виртуального потока всё равно выполняется на потоке ОС. Планировщик JDK выбирает для виртуального потока платформенный поток. Это называется смонтировать виртуальный поток. Выбранный платформенный поток называется носителем, по-английски carrier.

Носителями служат потоки пула `ForkJoinPool`. Имя носителя видно в строке `Thread.toString()` после символа `@`.

```java
AtomicReference<String> description = new AtomicReference<>();
Thread thread = Thread.ofVirtual().start(() -> description.set(Thread.currentThread().toString()));
thread.join();

assertThat(description.get()).startsWith("VirtualThread[").contains("@ForkJoinPool-");
```

Формат этой строки не входит в контракт Java. В новых версиях он может измениться. Поэтому не стройте на нём программу и используйте его только для наблюдения.

Носителей мало, а виртуальных потоков может быть очень много. Поэтому тысяча виртуальных потоков делит между собой небольшое число носителей.

```java
for (int index = 0; index < threadCount; index++) {
    threads.add(Thread.ofVirtual().start(() -> {
        String description = Thread.currentThread().toString();
        carriers.add(description.substring(description.indexOf('@') + 1));
    }));
}
...
assertThat(carriers).isNotEmpty().hasSizeLessThan(threadCount);
```

![Тысяча виртуальных потоков делит небольшое число носителей из пула ForkJoinPool](images/lesson01-carriers-forkjoinpool.png)

*Носителями служат платформенные потоки пула ForkJoinPool.*


Когда виртуальный поток блокируется, например в `sleep`, он отцепляется от носителя. Это называется размонтировать поток. Носитель сразу освобождается и берёт другой виртуальный поток.

Снаружи спящий виртуальный поток выглядит как обычный поток в состоянии `TIMED_WAITING`.

```java
Thread sleeper = Thread.ofVirtual().start(() -> {
    try {
        Thread.sleep(Duration.ofSeconds(5));
    } catch (InterruptedException interrupted) {
        // Тест прервёт сон в конце
    }
});
Thread.sleep(Duration.ofMillis(200));

assertThat(sleeper.getState()).isEqualTo(Thread.State.TIMED_WAITING);
```

![При блокировке виртуальный поток размонтируется, а его стек уходит в кучу](images/lesson01-unmount-heap-stack.png)

*Спящий виртуальный поток отпускает носитель, а стек хранится в куче.*


Освобождение носителя во время сна покажет урок 3 по времени выполнения.

Виртуальные потоки не работают быстрее платформенных. Они дают масштаб, а не скорость. Они подходят для задач, которые в основном ждут. Для долгих вычислений на процессоре они не нужны.

## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Javadoc класса Thread](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html)
- [Руководство Oracle по виртуальным потокам](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

## Пример в тестах

Примеры лежат в классе `Lesson01ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson01/examples/Lesson01ExamplesTest.java`.

Каждый тест из этого класса показывает один тезис. Сверху вниз они идут в таком порядке.

1. `virtualThreadKnowsThatItIsVirtual` и `platformThreadKnowsThatItIsNotVirtual` показывают ответ `isVirtual()`.
2. `virtualThreadIsAlwaysDaemon` показывает, что виртуальный поток всегда демон.
3. `virtualThreadHasEmptyNameByDefault` показывает пустое имя.
4. `runningVirtualThreadIsMountedOnCarrier` показывает носитель в строке потока.
5. `manyVirtualThreadsShareFewCarriers` показывает, что носителей меньше, чем потоков.
6. `sleepingVirtualThreadIsJustTimedWaiting` показывает состояние спящего потока.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson01.examples.Lesson01ExamplesTest"
```

В PowerShell перед командой нужно добавить `.\`. Все тесты должны быть зелёными.

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Чтобы запустить один тест, нажмите кнопку рядом с его методом.

## Задание

Нужно написать класс `ThreadKindProbe`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson01/ThreadKindProbe.java`. Каждый метод заготовки сейчас бросает `UnsupportedOperationException("TODO")`.

Метод `isVirtualInside` принимает строитель потока. Он запускает поток из строителя. Он возвращает то, что поток увидел через `Thread.currentThread().isVirtual()`.

Метод `isDaemonInside` делает то же самое для `isDaemon()`.

Метод `carrierNameInsideVirtualThread` запускает виртуальный поток. Он возвращает имя носителя из строки `Thread.currentThread().toString()`. Имя стоит после символа `@`.

Ответ появляется в запущенном потоке, а метод должен вернуть его в основной поток. Для этого подойдёт `AtomicBoolean` или `AtomicReference`. Перед возвратом нужно дождаться потока методом `join()`.

Тест задания называется `Lesson01ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson01/Lesson01ExerciseTest.java`. Пока заготовка не написана, он падает. Это нормально.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson01.Lesson01ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson01ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle. Если вы запускаете его иначе, откройте окно Gradle и выполните задачу `verification | exerciseTest`.

Задание принято, когда все пять тестов зелёные.
