# Урок 8. **structured concurrency**

После урока вы сможете объяснить, что делает `StructuredTaskScope`. Вы также напишете вручную то, что `StructuredTaskScope` делает сам. Урок опирается на класс `StructuredReportService` из проекта loom-aggregator.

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
  - [Ситуация](#lesson08-zadanie-situatsiya)
  - [Что нужно написать](#lesson08-zadanie-chto-napisat)
  - [Как проверить](#lesson08-zadanie-kak-proverit)
  - [Подсказка](#lesson08-zadanie-podskazka)

<a id="lesson08-teoriya"></a>
## Теория

<a id="lesson08-zachem-structured-concurrency"></a>
### Зачем **structured concurrency**

В уроке 7 мы собирали результаты через `Future`. Там каждая задача живёт сама по себе.

- Когда одна задача падает, остальные задачи продолжают работать.
- Сделать им **interrupt** приходится вручную.
- Общий **timeout** тоже приходится считать вручную.

**structured concurrency** решает эту проблему. **structured concurrency** это подход, при котором группа связанных задач считается одной единицей работы.

- Задачи группы начинаются и заканчиваются вместе.
- Ошибка одной задачи отменяет остальные задачи.
- Выйти из блока кода нельзя, пока не завершились все потоки группы.

В Java этот подход реализует `StructuredTaskScope`. Javadoc описывает его так: «StructuredTaskScope supports cases where execution of a task (a unit of work) splits into several concurrent subtasks, and where the subtasks must complete before the task continues».

<a id="lesson08-status-api"></a>
### Статус API

Статус API зависит от версии Java. В Java 27 `StructuredTaskScope` остаётся **preview API**.

- `StructuredTaskScope` это **sealed** интерфейс `StructuredTaskScope<T, R, R_X extends Throwable>` из пакета `java.util.concurrent`.
- В исходниках JDK 27 у интерфейса стоит аннотация `@PreviewFeature(feature = PreviewFeature.Feature.STRUCTURED_CONCURRENCY)`.
- В классе `jdk.internal.javac.PreviewFeature` эта функция описана как JEP 533 со статусом «Seventh Preview». Значит, это седьмое **preview**.
- Для **preview API** нужен флаг `--enable-preview`.

В проекте loom-aggregator этот флаг уже прописан в `build.gradle` для компиляции и для запуска тестов. Поэтому примеры этого урока работают без дополнительных настроек.

**preview API** может измениться в следующих версиях Java. Поэтому в задании этого урока мы не используем `StructuredTaskScope`, а повторяем его поведение на обычном `ExecutorService`.

IntelliJ IDEA 2024.3 может не знать Java 27 и подчёркивать эти классы красным. Это только подсказка редактора. Сборку и запуск тестов выполняет Gradle.

<a id="lesson08-open-fork-join"></a>
### `open`, `fork`, `join`

Группа задач называется **scope**. Отдельная задача внутри **scope** называется **subtask**. Работа со **scope** состоит из трёх шагов.

- Статический метод `StructuredTaskScope.open()` открывает новый **scope**. Javadoc описывает его так: «Opens a new StructuredTaskScope where join() waits for all subtasks to succeed or any subtask to fail».
- Метод `fork(Callable<? extends U> task)` запускает **subtask** и возвращает объект типа `StructuredTaskScope.Subtask`. Javadoc описывает его так: «Forks a subtask by starting a new thread in this scope to execute a value-returning method».
- Метод `join()` ждёт всю группу. Javadoc описывает его так: «Returns a result, or throws, after waiting for all subtasks to complete or the scope to be cancelled».

Результат **subtask** читается методом `get()` интерфейса `Subtask` после вызова `join()`.

**scope** открывают в `try` с ресурсами, потому что `StructuredTaskScope` наследует `AutoCloseable`. Метод `close()` закрывает **scope** в конце блока `try`.

Метод `open()` без параметров использует **Joiner** по умолчанию. **Joiner** это объект типа `StructuredTaskScope.Joiner`, который решает, чем закончится `join()`. Javadoc метода `open()` говорит, что вызов равен вызову `open` с **Joiner** из `Joiner.awaitAllSuccessfulOrThrow()`:

```java
static <T> StructuredTaskScope<T, Void, ExecutionException> open() {
    return open(Joiner.awaitAllSuccessfulOrThrow(), UnaryOperator.identity());
}
```

Реализацию интерфейса содержит класс `StructuredTaskScopeImpl` из того же пакета `java.util.concurrent`.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `open` и нажми `Ctrl+B`. IDEA откроет интерфейс `StructuredTaskScope`. Чтобы открыть реализацию `fork` или `join`, поставь курсор на метод и нажми `Ctrl+Alt+B`. IDEA откроет класс `StructuredTaskScopeImpl`.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

Пример открывает **scope**, запускает две **subtasks** и читает их результаты после `join()`.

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

Итак, мы открыли **scope** методом `StructuredTaskScope.open()`, запустили **subtasks** методом `fork` и дождались их методом `join()`. Все три метода объявлены в интерфейсе `java.util.concurrent.StructuredTaskScope`.

<a id="lesson08-kazhdaya-subtask-v-novom-virtual-thread"></a>
### Каждая **subtask** в новом **virtual thread**

Каждая **subtask** работает в новом **virtual thread**. Javadoc метода `fork` говорит об этом так: «If a ThreadFactory is not set, the fork(Callable) method creates an unnamed virtual thread to execute the subtask».

В исходниках это видно в классе `StructuredTaskScopeImpl`. Настройки по умолчанию создаются через `new ConfigImpl(Thread.ofVirtual().factory(), null, null)`. Значит, по умолчанию потоки для **subtasks** создаёт **factory** из урока 2.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

Пример проверяет внутри **subtask**, что её поток виртуальный.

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

Итак, метод `fork` интерфейса `StructuredTaskScope` запустил **subtask** в **virtual thread**. Поток создала **factory** из `Thread.ofVirtual().factory()`, которую задают настройки по умолчанию в классе `StructuredTaskScopeImpl`.

<a id="lesson08-get-tolko-posle-join"></a>
### `get` только после `join`

Читать результат до `join()` нельзя. Javadoc метода `Subtask.get()` говорит, что метод бросает `IllegalStateException`, «if the subtask has not completed or did not complete successfully, or this method is invoked outside the context of the onComplete(Subtask) method before the owner thread has joined».

Это защита от чтения неготового результата. Владелец **scope** должен сначала дождаться группы методом `join()`.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

Пример вызывает `get()` до `join()` и после него.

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

Итак, метод `get()` интерфейса `StructuredTaskScope.Subtask` бросил `IllegalStateException` до `join()` и вернул результат после `join()`.

![Вызов Subtask.get() до join() бросает IllegalStateException, после join() get() возвращает результат](images/lesson08-get-after-join.png)

*`get()` до `join()` бросает `IllegalStateException`. После `join()` та же `get()` возвращает результат **subtask**.*

<a id="lesson08-oshibka-otmenyaet-ostalnye-subtasks"></a>
### Ошибка отменяет остальные **subtasks**

Главное свойство `StructuredTaskScope` такое. Первая ошибка отменяет остальные **subtasks**.

Javadoc класса описывает это так: «If one of the subtasks fails then the other subtask is cancelled, and the join() method throws ExecutionException with the exception from the failed subtask as the cause».

- Метод `join()` бросает `ExecutionException` с причиной упавшей **subtask**.
- Отмена **scope** делает **interrupt** потокам незавершённых **subtasks**.
- Блок `try` не закроется, пока не завершатся все потоки.

Последний пункт обеспечивает метод `close()`. Javadoc описывает его так: «This method first cancels the scope, if not already cancelled. This interrupts the threads executing unfinished subtasks. This method then waits for all threads to finish».

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

Пример запускает медленную **subtask** на десять секунд и **subtask**, которая через сто миллисекунд бросает `IOException`.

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

Медленная **subtask** получила **interrupt** и не проспала десять секунд. Поэтому весь пример занял около ста миллисекунд.

![Первая ошибка отменяет остальные subtasks, join бросает ExecutionException](images/lesson08-fail-cancels-siblings.png)

*Ошибка одной **subtask** отменяет остальные, и `join` сообщает о причине.*

Итак, ошибка одной **subtask** отменила **scope**. Метод `join()` интерфейса `StructuredTaskScope` бросил `ExecutionException`, а метод `close()` дождался завершения всех потоков.

<a id="lesson08-obshchiy-timeout"></a>
### Общий **timeout**

**timeout** задаётся в настройках **scope** и действует на всю группу сразу.

- Настройки передают через метод `open(UnaryOperator<Configuration> configOperator)`. Функция получает объект типа `StructuredTaskScope.Configuration` и возвращает изменённый объект.
- Метод `withTimeout(Duration timeout)` интерфейса `Configuration` возвращает новые настройки с **timeout**. Javadoc описывает его так: «a new Configuration object with the given timeout».

Когда **timeout** истекает, **scope** отменяется. Javadoc метода `join()` описывает результат так: «If a timeout is configured and the timeout expires before or while waiting, it throws ExecutionException with a CancelledByTimeoutException as the cause».

Класс `StructuredTaskScope.CancelledByTimeoutException` появился в JDK 27 и тоже помечен как **preview API**.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

Пример открывает **scope** с **timeout** триста миллисекунд и запускает **subtask** на десять секунд.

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

Итак, мы задали общий **timeout** методом `withTimeout` интерфейса `StructuredTaskScope.Configuration`. Когда время вышло, `join()` бросил `ExecutionException` с причиной `CancelledByTimeoutException`.

<a id="lesson08-nasledovanie-scopedvalue"></a>
### Наследование `ScopedValue`

В уроке 6 обычный дочерний поток не увидел **binding** у `ScopedValue`. **subtasks** внутри **scope** этот **binding** наследуют.

Javadoc метода `open()` объясняет механизм так: «Construction captures the current thread's scoped value bindings for inheritance by threads forked in the scope».

- **scope** запоминает **bindings** владельца в момент создания.
- Каждая **subtask**, запущенная методом `fork`, получает эти **bindings**.
- Поэтому идентификатор запроса доходит до каждой **subtask** без копирования.

Запуск: `java --enable-preview --source 27 Name.java`, где `Name` это имя вашего класса.

Пример создаёт **binding** для `REQUEST_ID`, открывает внутри него **scope** и читает значение в **subtask**.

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

Итак, **subtask**, запущенная методом `fork`, увидела **binding** из `ScopedValue.where`. Эти **bindings** запомнил метод `StructuredTaskScope.open()` при создании **scope**.

Теперь сравните это с уроком 7. Там для **timeout** и отмены нужен был ручной учёт остатка времени и вызов `shutdownNow()`. Здесь это одна строка настроек и блок `try`.

В проекте loom-aggregator так устроен класс `StructuredReportService`.

- Он открывает **scope** с **timeout** из настройки `aggregator.timeout`.
- Новости загружаются во вложенном **scope**.
- Отмена внешнего **scope** доходит до вложенных **subtasks**.

[↑ К оглавлению](#toc)

<a id="lesson08-vyvody"></a>
## Выводы

- **structured concurrency** считает группу задач одной единицей работы. Задачи группы начинаются и заканчиваются вместе.
- `StructuredTaskScope` открывает **scope** методом `open()`, запускает **subtask** методом `fork` и ждёт группу методом `join()`.
- Результат **subtask** читают методом `get()` только после `join()`.
- Ошибка одной **subtask** отменяет остальные. Общий **timeout** отменяет весь **scope**.
- **subtasks** наследуют **binding** у `ScopedValue`.
- В Java 27 `StructuredTaskScope` остаётся **preview API** по JEP 533.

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

Примеры этого урока лежат в классе `Lesson08ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson08/examples/Lesson08ExamplesTest.java`.

Тесты идут в том же порядке, что и разделы теории. Это `forkJoinAndGetCollectResults`, `everyForkRunsInNewVirtualThread`, `getBeforeJoinIsForbidden`, `firstFailureCancelsSiblingsAndJoinThrows`, `timeoutCancelsWholeScope` и `forkedSubtasksInheritScopedValue`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson08.examples.Lesson08ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Запуск через Gradle обязателен, потому что флаг `--enable-preview` настроен в `build.gradle`.

[↑ К оглавлению](#toc)

<a id="lesson08-zadanie"></a>
## Задание

<a id="lesson08-zadanie-situatsiya"></a>
### Ситуация

Урок 8 показал, что `StructuredTaskScope` сам останавливает остальные **subtasks**, когда одна из них упала. Без `StructuredTaskScope` это приходится делать вручную. В уроке 7 вы делали такую работу с `Future`.

В задании вы пишете эту ручную версию в классе `FailFastAggregator`. `StructuredTaskScope` в задании использовать не нужно. Цель задания в том, чтобы увидеть, сколько кода стоит то, что `StructuredTaskScope` делает сам.

Класс принимает вызовы типа `Callable<String>` и запускает их одновременно. Как только любой вызов упал, класс сразу останавливает остальные вызовы и сообщает об ошибке.

Главная трудность в порядке ожидания. Если ждать результаты в порядке вызовов, о сбое последнего вызова вы узнаете только после завершения всех предыдущих. Вам нужно узнавать о сбое сразу, как только он случился.

<a id="lesson08-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать один класс `FailFastAggregator`. Он лежит в файле `src/main/java/ru/interview/loom/lessons/lesson08/FailFastAggregator.java`. Пакет класса `ru.interview.loom.lessons.lesson08`.

Метод `public List<String> collectOrFailFast(List<Callable<String>> calls) throws InterruptedException, ExecutionException` должен делать следующее.

- Метод запускает все вызовы одновременно в **virtual threads**.
- Метод возвращает результаты в порядке вызовов, а не в порядке завершения.
- Если любой вызов упал, метод сразу делает **interrupt** остальным вызовам.
- Метод бросает `ExecutionException` с причиной упавшего вызова.
- Метод не ждёт остальные вызовы до конца.
- Для пустого списка метод возвращает пустой список.

Другие классы и тесты менять не нужно.

В файле `TASKS.md` в корне проекта есть задание 7 с той же идеей. Оно выполняется на классе `FutureReportService`, а не на `FailFastAggregator`. Это задание удобно делать после задания этого урока.

<a id="lesson08-zadanie-kak-proverit"></a>
### Как проверить

Тест называется `Lesson08ExerciseTest`. Он лежит в файле `src/test/java/ru/interview/loom/lessons/lesson08/Lesson08ExerciseTest.java`.

Тест использует двух помощников из папки `src/test/java/ru/interview/loom/lessons/`. Писать их не нужно.

- Помощник `CallProbe` делает вызовы, которые спят заданное время, а потом возвращают строку или бросают ошибку.
- Помощник `InterruptionWatch` запоминает, что спящий вызов получил **interrupt**.

Тест состоит из четырёх проверок.

- Три вызова спят триста, сто и двести миллисекунд. Результаты должны прийти в порядке вызовов: `курс`, `котировка`, `новости`.
- Первый вызов спит десять секунд. Второй вызов через сто миллисекунд падает с `IOException`. Третий вызов спит десять секунд. Метод должен бросить `ExecutionException` с причиной `IOException` и вернуться быстрее чем за три секунды. Спящие вызовы должны получить **interrupt** в течение двух секунд.
- Первый вызов спит пятьдесят миллисекунд. Последний вызов через двести миллисекунд падает с `IllegalStateException`. Метод должен бросить `ExecutionException` с этой причиной.
- Для пустого списка метод должен вернуть пустой список.

Пока заготовка не написана, тест падает. Это нормально.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson08.Lesson08ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson08ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все четыре теста зелёные.

<a id="lesson08-zadanie-podskazka"></a>
### Подсказка

Посмотрите на класс `ExecutorCompletionService` из пакета `java.util.concurrent`. Его метод `take()` отдаёт вызовы в порядке завершения. Javadoc описывает этот метод так: «Retrieves and removes the Future representing the next completed task, waiting if none are yet present». Так вы узнаёте о сбое сразу.

Результаты нужно вернуть в исходном порядке. Поэтому запомните, какому номеру вызова соответствует каждый `Future`.

Причина упавшего вызова лежит в `ExecutionException`, которое бросает `Future.get()`. Пробросьте это исключение как есть.

Сделайте **interrupt** остальным вызовам через `cancel(true)` в блоке `finally`. Закрывайте **executor** после `cancel(true)`. Иначе `close` будет ждать спящие вызовы.

[↑ К оглавлению](#toc)
