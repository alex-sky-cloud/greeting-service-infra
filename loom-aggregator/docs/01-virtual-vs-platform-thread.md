# Урок 1. **virtual thread** и **platform thread**

После урока вы сможете объяснить, чем **virtual thread** отличается от **platform thread**. Вы узнаете, что такое **carrier thread** и что значат **mount** и **unmount**.

## Теория

### Два вида потоков

Поток в Java это объект класса `Thread`. Потоки бывают двух видов.

- **platform thread**
- **virtual thread**

### **platform thread**

**platform thread** это тонкая обёртка над **OS thread**. Он занимает свой **OS thread** на всё время жизни. Поэтому каждый **platform thread** имеет свой **OS thread**.

### **virtual thread**

**virtual thread** тоже объект `Thread`. Он не привязан к **OS thread**. Узнать вид потока можно методом `isVirtual()`.

```java

AtomicBoolean seenVirtual = new AtomicBoolean();
Thread thread = Thread.ofVirtual().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
thread.join();

assertThat(seenVirtual).isTrue();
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
AtomicBoolean seenVirtual = new AtomicBoolean(true);

// создаем платформенный поток и проверяем, является ли он виртуальным
Thread thread = Thread.ofPlatform().start(() -> seenVirtual.set(Thread.currentThread().isVirtual()));
thread.join();

assertThat(seenVirtual).isFalse(); // seenVirtual будет иметь false, так как поток не является виртуальным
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

### **daemon** и имя

**virtual thread** всегда **daemon**. Это значит, что JVM не ждёт его при выходе. Изменить это нельзя.

```java

Thread thread = Thread.ofVirtual().unstarted(() -> { });

assertThat(thread.isDaemon()).isTrue();
assertThatThrownBy(() -> thread.setDaemon(false)).isInstanceOf(IllegalArgumentException.class);
```

У **virtual thread** по умолчанию пустое имя. Имя можно задать при создании, это покажет урок 2.

```java
Thread thread = Thread.ofVirtual().unstarted(() -> { }); // `unstarted(...)` создаёт виртуальный поток, но не запускает его: объект

// чтобы запустить, нужно будет вызвать метод start(); `unstarted` создаёт сам поток с уже переданной задачей, но пока не запускает его. То есть - это отложенный запуск

assertThat(thread.getName()).isEmpty();
```

### **mount** и **carrier thread**

Код **virtual thread** всё равно выполняется на **OS thread**. 
 - **scheduler** JDK выбирает для **virtual thread** некоторый **platform thread**. 
   - **планировщик виртуальных потоков** JDK, работает поверх планировщика ОС: 
     - JDK решает, на какой **platform thread**, посадить **virtual thread** , а ОС затем планирует сами **platform threads** на ядра CPU.
 - Это называется **mount**. 
  -  **Mount** простыми словами означает вот что:
     - Пока код твоей **lambda** работает, **virtual thread** сидит на **carrier thread**. 
     - Это и есть состояние **mount**. 
     - Когда **lambda** закончилась, поток слезает с **carrier thread**. 
     - Поэтому имя **carrier thread** можно увидеть только изнутри **lambda**, через `Thread.currentThread()`.
 - Выбранный **platform thread** называется **carrier thread**.


**Virtual thread** может **unmount** (размонтирован) не только после конца lambda (см. Пример ниже), но и во время её выполнения — например, когда ждёт **I/O**. 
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
                    System.out.println("getName() carrier Thread:  " + Thread.currentThread().getName());
                    System.out.println("name of virtualThread: " + Thread.currentThread());
                  }
          );

  studyThread.join();

  System.out.println("after join: " + studyThread);
}
```

```textmate

getName() carrier Thread:  Virtual-study
name of virtualThread: VirtualThread[#26,Virtual-study]/runnable@ForkJoinPool-1-worker-1
after join: VirtualThread[#26,Virtual-study]/terminated

```

Формат этой строки не входит в контракт Java. В новых версиях он может измениться. Поэтому не стройте на нём программу и используйте его только для наблюдения.

### Много **virtual threads** на немногих **carrier threads**

**carrier threads** мало, а **virtual threads** может быть очень много. Поэтому тысяча **virtual threads** делит между собой небольшое число **carrier threads**.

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

![Тысяча virtual threads делит небольшое число carrier threads из thread pool ForkJoinPool](images/lesson01-carriers-forkjoinpool.png)

*Роль **carrier thread** выполняют **platform threads** из `ForkJoinPool`.*

### **unmount** при **blocking**

Когда **virtual thread** оказывается в **blocking**, например в `sleep`, он выполняет **unmount**. **carrier thread** сразу освобождается и берёт другой **virtual thread**.

Снаружи спящий **virtual thread** выглядит как обычный поток в состоянии `TIMED_WAITING`.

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

![При blocking virtual thread выполняет unmount, а его stack уходит в heap](images/lesson01-unmount-heap-stack.png)

*Спящий **virtual thread** освобождает **carrier thread**, а **stack** хранится в **heap**.*

Освобождение **carrier thread** во время сна покажет урок 3 по времени выполнения.

### Когда **virtual threads** уместны

**virtual threads** не работают быстрее **platform threads**. Они дают масштаб, а не скорость. Они подходят для задач, которые в основном ждут. Для долгих вычислений на процессоре они не нужны.

## Выводы

- **platform thread** занимает свой **OS thread** на всё время жизни.
- **virtual thread** не привязан к **OS thread**. Он выполняется на **OS thread** только после **mount** на **carrier thread**.
- **carrier threads** это **platform threads** из `ForkJoinPool`. Их мало, а **virtual threads** может быть очень много.
- При **blocking** происходит **unmount**, и **carrier thread** берёт другой **virtual thread**.
- **virtual threads** дают масштаб для задач, которые ждут. Они не ускоряют долгие вычисления на процессоре.

## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Javadoc класса Thread](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/Thread.html)
- [Руководство Oracle по virtual threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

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
