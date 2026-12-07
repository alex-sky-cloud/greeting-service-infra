# Урок 4. Ограничение параллелизма через Semaphore

После урока вы сможете ограничить число одновременных обращений к ресурсу, не используя пул потоков.

## Теория

Виртуальных потоков можно создавать сколько угодно. Но внешний ресурс этого не выдержит. База данных, биржа или чужой сервис принимают ограниченное число одновременных запросов.

Пул потоков раньше решал две задачи сразу. Он вёл потоки и заодно ограничивал нагрузку. С виртуальными потоками пул не нужен, а ограничение остаётся. Для него есть отдельный инструмент. Это `Semaphore`.

Сначала посмотрим, что бывает без ограничения. Пятьдесят задач стартуют почти вместе и работают одновременно.

```java
for (int index = 0; index < 50; index++) {
    executor.submit(meter.task(Duration.ofMillis(300)));
}
...
assertThat(meter.completed()).isEqualTo(50);
assertThat(meter.maxRunning()).isGreaterThan(10);
```

![Пятьдесят задач стартуют сразу и перегружают внешний ресурс](images/lesson04-without-limit.png)

*Без ограничения все задачи стартуют вместе и перегружают ресурс.*


Задачи в этом примере создаёт помощник `ConcurrencyMeter`. Он считает, сколько задач работало одновременно. Помощник лежит в `src/test/java/ru/interview/loom/lessons/ConcurrencyMeter.java`.

`Semaphore` хранит набор разрешений. Поток берёт разрешение методом `acquire()` и возвращает методом `release()`. Если разрешений нет, поток ждёт. Для виртуального потока это ожидание дёшево.

Пять разрешений значат, что одновременно работают не больше пяти задач.

```java
Semaphore permits = new Semaphore(5);
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int index = 0; index < 50; index++) {
        executor.submit(() -> {
            permits.acquire();
            try {
                meter.task(Duration.ofMillis(30)).run();
            } finally {
                permits.release();
            }
            return null;
        });
    }
}
```

Все пятьдесят задач выполнятся, но не больше пяти сразу.

```java
assertThat(meter.completed()).isEqualTo(50);
assertThat(meter.maxRunning()).isBetween(2, 5);
```

![Семафор с пятью разрешениями пропускает не больше пяти задач сразу](images/lesson04-semaphore-permits.png)

*Семафор пропускает только столько задач, сколько есть разрешений.*


Метод `release()` всегда пишут в блоке `finally`. Если задача упадёт, разрешение всё равно вернётся. Без `finally` потерянные разрешения со временем остановят все потоки.

```java
permits.acquire();
try {
    throw new IllegalStateException("задача упала");
} finally {
    permits.release();
}
...
assertThat(permits.availablePermits()).isEqualTo(1);
```

Ждать разрешение можно ограниченное время. Метод `tryAcquire` с таймаутом возвращает `false`, если разрешения не нашлось.

```java
Semaphore permits = new Semaphore(1);
permits.acquire();

boolean acquired = permits.tryAcquire(100, TimeUnit.MILLISECONDS);

assertThat(acquired).isFalse();
```

После `release()` разрешение снова доступно.

```java
permits.release();
assertThat(permits.tryAcquire(100, TimeUnit.MILLISECONDS)).isTrue();
```

Тысяча потоков может ждать десять разрешений. Девятьсот девяносто потоков стоят в очереди, и ни один из них не занимает поток ОС.

```java
Semaphore permits = new Semaphore(10);
...
assertThat(meter.completed()).isEqualTo(1_000);
assertThat(meter.maxRunning()).isLessThanOrEqualTo(10);
```

![Девятьсот девяносто виртуальных потоков ждут десять разрешений и не занимают поток ОС](images/lesson04-waiting-is-cheap.png)

*Ожидание разрешения не занимает поток операционной системы.*


Руководство Oracle объясняет, что семафор и пул потоков устроены одинаково. И там и там образуется очередь. В пуле ждут задачи, а у семафора ждут сами виртуальные потоки.

Если ресурс уже защищён пулом, например пулом соединений с базой, добавлять семафор сверху не нужно. Пул соединений сам работает как семафор.

В проекте loom-aggregator эта тема стоит в задании 4 из файла `TASKS.md`. Биржа принимает только два одновременных запроса. Для задания 4 нужен именно `Semaphore` в `ExternalServicesClient.stockQuote`.

## Ссылки

- [Руководство Oracle, раздел об ограничении параллелизма семафорами](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса Semaphore](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Semaphore.html)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)

## Пример в тестах

Примеры лежат в классе `Lesson04ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson04/examples/Lesson04ExamplesTest.java`.

Тесты идут в порядке теории. Это `withoutLimitManyTasksRunTogether`, `semaphoreKeepsAtMostFiveTasksRunning`, `releaseInFinallyReturnsPermitAfterFailure`, `tryAcquireWithTimeoutGivesUpWhenNoPermits` и `thousandWaitingThreadsAreFine`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson04.examples.Lesson04ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

## Задание

Нужно написать класс `LimitedRunner`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson04/LimitedRunner.java`.

Метод `runAll` принимает список задач и лимит. Он выполняет каждую задачу в своём виртуальном потоке. Одновременно работает не больше задач, чем разрешает лимит. Метод возвращается, когда все задачи закончились.

Если одна задача бросила исключение, остальные задачи всё равно должны выполниться. Для этого возвращайте разрешение в блоке `finally`.

Тест задания называется `Lesson04ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson04/Lesson04ExerciseTest.java`. Тест с упавшей задачей зависнет, если разрешение не вернётся. Поэтому у него стоит ограничение времени в десять секунд.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson04.Lesson04ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson04ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.
