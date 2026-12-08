# Урок 8. **structured concurrency**

После урока вы сможете объяснить, что делает `StructuredTaskScope`, и напишете вручную то, что он делает сам. Урок опирается на `StructuredReportService` из проекта loom-aggregator.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson08-teoriya)
  - [Зачем structured concurrency](#lesson08-zachem-structured-concurrency)
  - [Статус API](#lesson08-status-api)
  - [open, fork, join](#lesson08-open-fork-join)
  - [Каждая subtask в новом virtual thread](#lesson08-kazhdaya-subtask-v-novom-virtual-thread)
  - [get только после join](#lesson08-get-tolko-posle-join)
  - [Ошибка отменяет остальные subtasks](#lesson08-oshibka-otmenyaet-ostalnye-subtasks)
  - [Общий timeout](#lesson08-obshchiy-timeout)
  - [Наследование ScopedValue](#lesson08-nasledovanie-scopedvalue)
- [Выводы](#lesson08-vyvody)
- [Ссылки](#lesson08-ssylki)
- [Пример в тестах](#lesson08-primer-v-testakh)
- [Задание](#lesson08-zadanie)

<a id="lesson08-teoriya"></a>
## Теория

<a id="lesson08-zachem-structured-concurrency"></a>
### Зачем **structured concurrency**

В уроке 7 мы собирали результаты на `Future`. Там каждая задача живёт сама по себе. Когда одна задача падает, остальные продолжают работать. Сделать им **interrupt** приходится вручную.

**structured concurrency** решает это. Группа связанных задач считается одной единицей работы.

- Задачи группы начинаются и заканчиваются вместе.
- Ошибка одной задачи отменяет остальные.
- Выйти из блока нельзя, пока не завершились все потоки группы.

<a id="lesson08-status-api"></a>
### Статус API

Статус API зависит от версии. В Java 27 `StructuredTaskScope` остаётся **preview API**. Это седьмое **preview** по JEP 533. Для него нужен флаг `--enable-preview`. В проекте loom-aggregator флаг уже прописан в `build.gradle` для компиляции и для запуска тестов. Поэтому примеры этого урока работают без дополнительных настроек.

Так как API в статусе **preview**, он может измениться в следующих версиях. Поэтому в задании этого урока мы не используем его, а повторяем его поведение на обычном `ExecutorService`.

IntelliJ IDEA 2024.3 может не знать Java 27 и подчёркивать эти классы красным. Это подсказка редактора. Сборку и запуск тестов делает Gradle.

<a id="lesson08-open-fork-join"></a>
### `open`, `fork`, `join`

Группа задач называется **scope**. Её открывают методом `StructuredTaskScope.open()`. Метод `fork` запускает **subtask** в новом **virtual thread** и возвращает `Subtask`. Метод `join()` ждёт всю группу. Результат **subtask** читается методом `get()` после `join()`.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

```java
public static void main(String[] args) throws Exception {
    try (var scope = StructuredTaskScope.open()) {
        Subtask<String> rate = scope.fork(() -> sleeping("курс", Duration.ofMillis(100)));
        Subtask<String> quote = scope.fork(() -> sleeping("котировка", Duration.ofMillis(100)));

        scope.join();

        System.out.println("курс: " + rate.get());
        System.out.println("котировка: " + quote.get());
    }
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
курс: курс
котировка: котировка
```

![StructuredTaskScope это дерево владельца и дочерних subtasks, результат читают после join](images/lesson08-scope-tree.png)

*Группа задач начинается и заканчивается вместе внутри одного **scope**.*

<a id="lesson08-kazhdaya-subtask-v-novom-virtual-thread"></a>
### Каждая **subtask** в новом **virtual thread**

Каждая **subtask** работает в новом **virtual thread**.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

```java
public static void main(String[] args) throws Exception {
    try (var scope = StructuredTaskScope.open()) {
        Subtask<Boolean> isVirtual = scope.fork(() -> Thread.currentThread().isVirtual());

        scope.join();

        System.out.println("subtask работала в virtual thread: " + isVirtual.get());
    }
}
```

Вывод:

```text
subtask работала в virtual thread: true
```

<a id="lesson08-get-tolko-posle-join"></a>
### `get` только после `join`

Читать результат до `join()` нельзя. Метод `get()` бросает `IllegalStateException`. Это защита от чтения неготового результата.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

```java
public static void main(String[] args) throws Exception {
    try (var scope = StructuredTaskScope.open()) {
        Subtask<String> rate = scope.fork(() -> sleeping("курс", Duration.ofMillis(100)));

        try {
            rate.get();
        } catch (IllegalStateException error) {
            System.out.println("get() до join(): " + error.getClass().getSimpleName());
        }

        scope.join();
        System.out.println("get() после join(): " + rate.get());
    }
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
get() до join(): IllegalStateException
get() после join(): курс
```

<a id="lesson08-oshibka-otmenyaet-ostalnye-subtasks"></a>
### Ошибка отменяет остальные **subtasks**

Главное свойство такое. Первая ошибка отменяет остальные **subtasks**. Метод `join()` бросает `ExecutionException` с причиной упавшей **subtask**. Блок `try` не закроется, пока не завершатся все потоки. Но медленная **subtask** получила **interrupt** и не спит десять секунд.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

```java
public static void main(String[] args) throws InterruptedException {
    CountDownLatch interrupted = new CountDownLatch(1);
    long startedAt = System.nanoTime();
    try (var scope = StructuredTaskScope.open()) {
        scope.fork(() -> {
            try {
                return sleeping("новости", Duration.ofSeconds(10));
            } catch (InterruptedException error) {
                interrupted.countDown();
                throw error;
            }
        });
        scope.fork(() -> {
            Thread.sleep(Duration.ofMillis(100));
            throw new IOException("биржа недоступна");
        });

        try {
            scope.join();
        } catch (ExecutionException error) {
            System.out.println("join() бросил: " + error.getClass().getSimpleName());
            System.out.println("причина: " + error.getCause().getClass().getSimpleName()
                    + ": " + error.getCause().getMessage());
        }
    }
    System.out.println("время, мс: " + Duration.ofNanos(System.nanoTime() - startedAt).toMillis());
    System.out.println("медленная subtask получила interrupt: " + interrupted.await(2, TimeUnit.SECONDS));
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
join() бросил: ExecutionException
причина: IOException: биржа недоступна
время, мс: 123
медленная subtask получила interrupt: true
```

Время зависит от машины.

![Первая ошибка отменяет остальные subtasks, join бросает ExecutionException](images/lesson08-fail-cancels-siblings.png)

*Ошибка одной **subtask** отменяет остальные, и `join` сообщает о причине.*

<a id="lesson08-obshchiy-timeout"></a>
### Общий **timeout**

**timeout** задаётся в настройках **scope** и общий на всю группу. По его истечении **scope** отменяется. Метод `join()` бросает `ExecutionException`, а причиной служит `CancelledByTimeoutException`.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

```java
public static void main(String[] args) throws InterruptedException {
    try (var scope = StructuredTaskScope.open(configuration -> configuration.withTimeout(Duration.ofMillis(300)))) {
        scope.fork(() -> sleeping("медленно", Duration.ofSeconds(10)));

        try {
            scope.join();
        } catch (ExecutionException error) {
            System.out.println("join() бросил: " + error.getClass().getSimpleName());
            System.out.println("причина: " + error.getCause().getClass().getSimpleName());
        }
    }
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
join() бросил: ExecutionException
причина: CancelledByTimeoutException
```

![По истечении timeout весь scope отменяется, причина это CancelledByTimeoutException](images/lesson08-timeout.png)

*По истечении общего **timeout** весь **scope** отменяется.*

<a id="lesson08-nasledovanie-scopedvalue"></a>
### Наследование `ScopedValue`

В уроке 6 обычный дочерний поток не увидел **binding** у `ScopedValue`. **subtasks** внутри **scope** его наследуют. Поэтому идентификатор запроса доходит до каждой **subtask** без копирования.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

```java
public static void main(String[] args) throws Exception {
    String seenInSubtask = ScopedValue.where(REQUEST_ID, "req-42").call(() -> {
        try (var scope = StructuredTaskScope.open()) {
            Subtask<String> subtask = scope.fork(REQUEST_ID::get);
            scope.join();
            return subtask.get();
        }
    });

    System.out.println("subtask увидела REQUEST_ID: " + seenInSubtask);
}

private static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();
```

Вывод:

```text
subtask увидела REQUEST_ID: req-42
```

![subtasks StructuredTaskScope наследуют binding ScopedValue владельца](images/lesson08-scopedvalue-inherited.png)

*Каждая **subtask** внутри **scope** наследует **binding** у `ScopedValue` владельца.*

Теперь сравните с уроком 7. Там для **timeout** и отмены нужен был ручной учёт остатка времени и `shutdownNow()`. Здесь это одна строка настроек и блок `try`.

В проекте loom-aggregator так устроен `StructuredReportService`. Он открывает **scope** с **timeout** из `aggregator.timeout`. Новости грузятся во вложенном **scope**. Отмена внешнего **scope** доходит до вложенных **subtasks**.

[↑ К оглавлению](#toc)

<a id="lesson08-vyvody"></a>
## Выводы

- **structured concurrency** считает группу задач одной единицей работы. Они начинаются и заканчиваются вместе.
- `StructuredTaskScope` открывает **scope**, запускает **subtask** методом `fork` и ждёт группу методом `join()`.
- Результат читают через `get()` только после `join()`.
- Ошибка одной **subtask** отменяет остальные. Общий **timeout** отменяет весь **scope**.
- **subtasks** наследуют **binding** у `ScopedValue`. В Java 27 `StructuredTaskScope` остаётся **preview API**.

[↑ К оглавлению](#toc)

<a id="lesson08-ssylki"></a>
## Ссылки

- [JEP 533, Structured Concurrency, Seventh Preview, Java 27](https://openjdk.org/jeps/533)
- [Javadoc класса StructuredTaskScope](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/StructuredTaskScope.html)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle по virtual threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

[↑ К оглавлению](#toc)

<a id="lesson08-primer-v-testakh"></a>
## Пример в тестах

Примеры лежат в классе `Lesson08ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson08/examples/Lesson08ExamplesTest.java`.

Тесты идут в порядке теории. Это `forkJoinAndGetCollectResults`, `everyForkRunsInNewVirtualThread`, `getBeforeJoinIsForbidden`, `firstFailureCancelsSiblingsAndJoinThrows`, `timeoutCancelsWholeScope` и `forkedSubtasksInheritScopedValue`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson08.examples.Lesson08ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Запуск через Gradle обязателен, потому что флаг `--enable-preview` настроен в `build.gradle`.

[↑ К оглавлению](#toc)

<a id="lesson08-zadanie"></a>
## Задание

Нужно написать класс `FailFastAggregator`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson08/FailFastAggregator.java`.

Это ручная версия того, что `StructuredTaskScope` делает сам. Использовать `StructuredTaskScope` в задании не нужно.

Метод `collectOrFailFast` принимает список вызовов. Он запускает все вызовы одновременно в **virtual threads**. Он возвращает результаты в порядке вызовов.

Если любой вызов упал, метод сразу делает **interrupt** остальным вызовам. Он бросает `ExecutionException` с причиной упавшего вызова. Ждать остальные вызовы до конца не нужно.

Если ждать результаты в порядке вызовов, о сбое последнего вызова узнают поздно. Посмотрите на `ExecutorCompletionService`. Его метод `take()` отдаёт вызовы в порядке завершения. Запомните, какой вызов был каким по номеру, чтобы вернуть результаты в исходном порядке. **interrupt** остальных вызовов сделайте в блоке `finally`.

Эта подсказка совпадает с заданием 7 из файла `TASKS.md`. Решив этот урок, вы получите основу для задания 7 и сможете сравнить объём кода со `StructuredTaskScope`.

Тест задания называется `Lesson08ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson08/Lesson08ExerciseTest.java`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson08.Lesson08ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson08ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все четыре теста зелёные.

[↑ К оглавлению](#toc)
