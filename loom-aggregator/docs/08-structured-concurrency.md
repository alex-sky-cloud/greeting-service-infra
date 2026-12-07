# Урок 8. Структурная конкурентность

После урока вы сможете объяснить, что делает `StructuredTaskScope`, и напишете вручную то, что он делает сам. Урок опирается на `StructuredReportService` из проекта loom-aggregator.

## Теория

В уроке 7 мы собирали результаты на `Future`. Там каждая задача живёт сама по себе. Когда одна задача падает, остальные продолжают работать. Прервать их приходится вручную.

Структурная конкурентность решает это. Группа связанных задач считается одной единицей работы. Задачи группы начинаются и заканчиваются вместе. Ошибка одной задачи отменяет остальные. Выйти из блока нельзя, пока не завершились все потоки группы.

Статус API зависит от версии. В Java 27 `StructuredTaskScope` остаётся preview API. Это седьмое preview по JEP 533. Для него нужен флаг `--enable-preview`. В проекте loom-aggregator флаг уже прописан в `build.gradle` для компиляции и для запуска тестов. Поэтому примеры этого урока работают без дополнительных настроек.

Так как API в статусе preview, он может измениться в следующих версиях. Поэтому в задании этого урока мы не используем его, а повторяем его поведение на обычном `ExecutorService`.

IntelliJ IDEA 2024.3 может не знать Java 27 и подчёркивать эти классы красным. Это подсказка редактора. Сборку и запуск тестов делает Gradle.

Группа задач называется scope. Её открывают методом `StructuredTaskScope.open()`. Метод `fork` запускает подзадачу в новом виртуальном потоке и возвращает `Subtask`. Метод `join()` ждёт всю группу. Результат подзадачи читается методом `get()` после `join()`.

```java
try (var scope = StructuredTaskScope.open()) {
    Subtask<String> rate = scope.fork(probe.sleeping("курс", Duration.ofMillis(100)));
    Subtask<String> quote = scope.fork(probe.sleeping("котировка", Duration.ofMillis(100)));

    scope.join();

    assertThat(rate.get()).isEqualTo("курс");
    assertThat(quote.get()).isEqualTo("котировка");
}
```

![StructuredTaskScope это дерево владельца и дочерних подзадач, результат читают после join](images/lesson08-scope-tree.png)

*Группа задач начинается и заканчивается вместе внутри одного scope.*


Каждая подзадача работает в новом виртуальном потоке.

```java
Subtask<Boolean> isVirtual = scope.fork(() -> Thread.currentThread().isVirtual());

scope.join();

assertThat(isVirtual.get()).isTrue();
```

Читать результат до `join()` нельзя. Метод `get()` бросает `IllegalStateException`. Это защита от чтения неготового результата.

```java
Subtask<String> rate = scope.fork(probe.sleeping("курс", Duration.ofMillis(100)));

assertThatThrownBy(rate::get).isInstanceOf(IllegalStateException.class);

scope.join();
```

Главное свойство такое. Первая ошибка отменяет остальные подзадачи. Метод `join()` бросает `ExecutionException` с причиной упавшей подзадачи. Блок `try` не закроется, пока не завершатся все потоки. Но медленная подзадача получила прерывание и не спит десять секунд.

```java
try (var scope = StructuredTaskScope.open()) {
    scope.fork(probe.sleeping("новости", Duration.ofSeconds(10)));
    scope.fork(probe.failingAfter(Duration.ofMillis(100), new IOException("биржа недоступна")));

    assertThatThrownBy(scope::join)
            .isInstanceOf(ExecutionException.class)
            .hasCauseInstanceOf(IOException.class);
}
...
assertThat(elapsed).isLessThan(Duration.ofSeconds(3));
assertThat(probe.awaitInterruption(Duration.ofSeconds(2))).isTrue();
```

![Первая ошибка отменяет остальные подзадачи, join бросает ExecutionException](images/lesson08-fail-cancels-siblings.png)

*Ошибка одной подзадачи отменяет остальные, и join сообщает о причине.*


Таймаут задаётся в настройках scope и общий на всю группу. По его истечении scope отменяется. Метод `join()` бросает `ExecutionException`, а причиной служит `CancelledByTimeoutException`.

```java
try (var scope = StructuredTaskScope.open(configuration -> configuration.withTimeout(Duration.ofMillis(300)))) {
    scope.fork(probe.sleeping("медленно", Duration.ofSeconds(10)));

    assertThatThrownBy(scope::join)
            .isInstanceOf(ExecutionException.class)
            .hasCauseInstanceOf(CancelledByTimeoutException.class);
}
```

![По истечении таймаута весь scope отменяется, причина это CancelledByTimeoutException](images/lesson08-timeout.png)

*По истечении общего таймаута весь scope отменяется.*


В уроке 6 обычный дочерний поток не увидел привязку `ScopedValue`. Подзадачи scope её наследуют. Поэтому идентификатор запроса доходит до каждой подзадачи без копирования.

```java
String seenInSubtask = ScopedValue.where(REQUEST_ID, "req-42").call(() -> {
    try (var scope = StructuredTaskScope.open()) {
        Subtask<String> subtask = scope.fork(REQUEST_ID::get);
        scope.join();
        return subtask.get();
    }
});

assertThat(seenInSubtask).isEqualTo("req-42");
```

![Подзадачи StructuredTaskScope наследуют привязку ScopedValue владельца](images/lesson08-scopedvalue-inherited.png)

*Подзадачи scope наследуют привязку ScopedValue владельца.*


Теперь сравните с уроком 7. Там для таймаута и отмены нужен был ручной учёт остатка времени и `shutdownNow()`. Здесь это одна строка настроек и блок `try`.

В проекте loom-aggregator так устроен `StructuredReportService`. Он открывает scope с таймаутом из `aggregator.timeout`. Новости грузятся во вложенном scope. Отмена внешнего scope доходит до вложенных подзадач.

## Ссылки

- [JEP 533, Structured Concurrency, Seventh Preview, Java 27](https://openjdk.org/jeps/533)
- [Javadoc класса StructuredTaskScope](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/StructuredTaskScope.html)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle по виртуальным потокам](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

## Пример в тестах

Примеры лежат в классе `Lesson08ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson08/examples/Lesson08ExamplesTest.java`.

Тесты идут в порядке теории. Это `forkJoinAndGetCollectResults`, `everyForkRunsInNewVirtualThread`, `getBeforeJoinIsForbidden`, `firstFailureCancelsSiblingsAndJoinThrows`, `timeoutCancelsWholeScope` и `forkedSubtasksInheritScopedValue`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson08.examples.Lesson08ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Запуск через Gradle обязателен, потому что флаг `--enable-preview` настроен в `build.gradle`.

## Задание

Нужно написать класс `FailFastAggregator`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson08/FailFastAggregator.java`.

Это ручная версия того, что `StructuredTaskScope` делает сам. Использовать `StructuredTaskScope` в задании не нужно.

Метод `collectOrFailFast` принимает список вызовов. Он запускает все вызовы одновременно в виртуальных потоках. Он возвращает результаты в порядке вызовов.

Если любой вызов упал, метод сразу прерывает остальные вызовы. Он бросает `ExecutionException` с причиной упавшего вызова. Ждать остальные вызовы до конца не нужно.

Если ждать результаты в порядке вызовов, о сбое последнего вызова узнают поздно. Посмотрите на `ExecutorCompletionService`. Его метод `take()` отдаёт вызовы в порядке завершения. Запомните, какой вызов был каким по номеру, чтобы вернуть результаты в исходном порядке. Прерывание остальных вызовов сделайте в блоке `finally`.

Эта подсказка совпадает с заданием 7 из файла `TASKS.md`. Решив этот урок, вы получите основу для задания 7 и сможете сравнить объём кода со `StructuredTaskScope`.

Тест задания называется `Lesson08ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson08/Lesson08ExerciseTest.java`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson08.Lesson08ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson08ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все четыре теста зелёные.
