# Урок 7. Агрегация нескольких вызовов с общим таймаутом

После урока вы сможете собрать результаты нескольких параллельных вызовов в один ответ и уложить их в общий таймаут. Вы увидите, какую работу при этом приходится делать вручную. Это подготовка к уроку 8.

## Теория

Агрегатор делает несколько независимых вызовов и собирает один ответ. В проекте loom-aggregator это курс валюты, котировка биржи и новости. Если вызывать их по очереди, время ответа равно сумме. Если вызывать параллельно, время ответа равно самому медленному вызову.

Параллельный запуск с виртуальными потоками простой. Метод `submit` запускает задачу в новом виртуальном потоке и сразу возвращает `Future`. Метод `get()` ждёт результат.

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    Future<String> rate = executor.submit(probe.sleeping("курс", Duration.ofMillis(100)));

    assertThat(rate.get()).isEqualTo("курс");
}
```

Вызовы в этом уроке создаёт помощник `CallProbe`. Он лежит в `src/test/java/ru/interview/loom/lessons/CallProbe.java`. Вызов `sleeping` спит заданное время и возвращает результат. Вызов `failingAfter` спит и потом бросает исключение. Если сон прервали, вызов запоминает это.

Три вызова по триста миллисекунд идут параллельно. Всё занимает около трёхсот миллисекунд, а не девятисот.

```java
Future<String> rate = executor.submit(probe.sleeping("курс", Duration.ofMillis(300)));
Future<String> quote = executor.submit(probe.sleeping("котировка", Duration.ofMillis(300)));
Future<String> news = executor.submit(probe.sleeping("новости", Duration.ofMillis(300)));

assertThat(List.of(rate.get(), quote.get(), news.get())).containsExactly("курс", "котировка", "новости");
```

![Три параллельных вызова занимают около 300 мс, а не 900](images/lesson07-parallel-calls.png)

*Три параллельных вызова занимают время самого медленного, а не сумму.*


Теперь таймаут. Метод `get` с таймаутом бросает `TimeoutException`, если результат не успел.

Тут есть ловушка. `TimeoutException` не останавливает задачу. Задача продолжает работать в фоне и доработает сама. Это утечка работы.

```java
assertThatThrownBy(() -> slow.get(100, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
assertThat(finished).isFalse();
// Задачу никто не отменял, она доработает сама. Это и есть утечка работы
assertThat(slow.get()).isEqualTo("готово");
```

![TimeoutException не останавливает задачу, она дорабатывает сама, это утечка работы](images/lesson07-timeout-leaks.png)

*Исключение по таймауту не отменяет задачу, и работа утекает в фон.*


Чтобы остановить задачу, её нужно отменить. Метод `cancel(true)` прерывает поток задачи. Задача получает `InterruptedException` в блокирующем вызове.

```java
Future<String> slow = executor.submit(probe.sleeping("поздно", Duration.ofSeconds(10)));
Thread.sleep(100);

slow.cancel(true);

assertThat(slow.isCancelled()).isTrue();
assertThat(probe.awaitInterruption(Duration.ofSeconds(2))).isTrue();
```

Если нужно остановить все задачи сразу, есть `shutdownNow()`. Он прерывает все выполняющиеся задачи executor.

```java
ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
executor.submit(probe.sleeping("первый", Duration.ofSeconds(10)));
Thread.sleep(100);

executor.shutdownNow();

assertThat(probe.awaitInterruption(Duration.ofSeconds(2))).isTrue();
```

Сбой вызова приходит из `get()` как `ExecutionException`. Настоящая причина лежит в `getCause()`.

```java
Future<String> broken = executor.submit(
        probe.failingAfter(Duration.ofMillis(10), new IllegalStateException("биржа недоступна")));

assertThatThrownBy(broken::get)
        .isInstanceOf(ExecutionException.class)
        .hasCauseInstanceOf(IllegalStateException.class)
        .hasRootCauseMessage("биржа недоступна");
```

У `Future` нет общего таймаута. Таймаут задаётся на каждый `get`. Поэтому общий таймаут считают вручную. Берут момент окончания и перед каждым `get` вычисляют остаток времени. Остаток может стать нулём или отрицательным. Для уже готового результата это не мешает, `get` вернёт его сразу.

```java
Future<String> quick = executor.submit(() -> "быстро");
Thread.sleep(100);

// Остаток общего времени может стать нулём. Готовый результат всё равно отдаётся
assertThat(quick.get(0, TimeUnit.MILLISECONDS)).isEqualTo("быстро");
```

![Общий дедлайн считают вручную, опоздавшие задачи прерывают через cancel](images/lesson07-shared-deadline.png)

*Общий дедлайн считают вручную, а опоздавшие задачи прерывают.*


Задание этого урока собирает всё вместе. Нужно запустить вызовы, считать общий остаток, при таймауте прервать всё незавершённое и честно сообщить об ошибке вызова.

Так сделан класс `FutureReportService` в проекте. В режиме `wait` executor закрывается через `close()` и ждёт все задачи, даже ненужные. В режиме `leak` задачи переживают запрос. Тесты `futuresWaitForUselessSubtasks` и `futuresLeakWorkAfterResponse` в `ReportScenariosTest` показывают оба поведения.

## Ссылки

- [Javadoc интерфейса ExecutorService](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/ExecutorService.html)
- [Javadoc интерфейса Future](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Future.html)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle по виртуальным потокам](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

## Пример в тестах

Примеры лежат в классе `Lesson07ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson07/examples/Lesson07ExamplesTest.java`.

Тесты идут в порядке теории. Это `submitReturnsFutureAndGetWaitsForResult`, `parallelCallsTakeAsLongAsTheSlowestOne`, `getWithTimeoutThrowsButTaskKeepsRunning`, `cancelWithInterruptStopsTask`, `shutdownNowInterruptsEveryRunningTask`, `failureOfCallIsWrappedIntoExecutionException` и `getOfCompletedFutureIgnoresZeroTimeout`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson07.examples.Lesson07ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

## Задание

Нужно написать класс `TimedAggregator`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson07/TimedAggregator.java`.

Метод `collectAll` принимает список вызовов и общий таймаут. Он запускает все вызовы одновременно в виртуальных потоках. Он возвращает результаты в порядке вызовов.

Таймаут общий на все вызовы, а не на каждый. Если время вышло, метод бросает `TimeoutException`. Перед выходом из метода все незавершённые вызовы должны получить прерывание.

Если вызов завершился ошибкой, метод бросает `ExecutionException`.

Посчитайте момент окончания один раз перед ожиданием. Перед каждым `get` вычисляйте остаток. Прерывание всех задач сделайте в блоке `finally`.

Тест задания называется `Lesson07ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson07/Lesson07ExerciseTest.java`. Тест `timeoutIsSharedByAllCalls` ловит решение, где каждый вызов ждёт свой полный таймаут.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson07.Lesson07ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson07ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.
