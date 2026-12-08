# Урок 4. Ограничение параллелизма через `Semaphore`

После урока вы сможете ограничить число одновременных обращений к ресурсу, не используя **thread pool**.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson04-teoriya)
  - [Зачем ограничение, если virtual threads дешёвые](#lesson04-zachem-ogranichenie-esli-virtual-threads-deshevye)
  - [Что бывает без ограничения](#lesson04-chto-byvaet-bez-ogranicheniya)
  - [permit в Semaphore](#lesson04-permit-v-semaphore)
  - [release в finally](#lesson04-release-v-finally)
  - [tryAcquire с timeout](#lesson04-tryacquire-s-timeout)
  - [Ожидание дешёвое](#lesson04-ozhidanie-deshevoe)
  - [Semaphore и thread pool](#lesson04-semaphore-i-thread-pool)
- [Выводы](#lesson04-vyvody)
- [Ссылки](#lesson04-ssylki)
- [Пример в тестах](#lesson04-primer-v-testakh)
- [Задание](#lesson04-zadanie)

<a id="lesson04-teoriya"></a>
## Теория

<a id="lesson04-zachem-ogranichenie-esli-virtual-threads-deshevye"></a>
### Зачем ограничение, если **virtual threads** дешёвые

**virtual threads** можно создавать сколько угодно. Но внешний ресурс этого не выдержит. База данных, биржа или чужой сервис принимают ограниченное число одновременных запросов.

**thread pool** раньше решал две задачи сразу.

- Он вёл потоки.
- Он заодно ограничивал нагрузку.

С **virtual threads** **thread pool** не нужен, а ограничение остаётся. Для него есть отдельный инструмент. Это `Semaphore`.

<a id="lesson04-chto-byvaet-bez-ogranicheniya"></a>
### Что бывает без ограничения

Сначала посмотрим, что бывает без ограничения. Пятьдесят задач стартуют почти вместе и работают одновременно.

```java
public static void main(String[] args) {
    ConcurrencyMeter meter = new ConcurrencyMeter();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int index = 0; index < 50; index++) {
            executor.submit(() -> {
                meter.runTask(Duration.ofMillis(300));
                return null;
            });
        }
    }

    System.out.println("завершено задач: " + meter.completed());
    System.out.println("максимум одновременно: " + meter.maxRunning());
}

static final class ConcurrencyMeter {
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger maxRunning = new AtomicInteger();
    private final AtomicInteger completed = new AtomicInteger();

    void runTask(Duration pause) throws InterruptedException {
        int now = running.incrementAndGet();
        maxRunning.accumulateAndGet(now, Math::max);
        try {
            Thread.sleep(pause);
        } finally {
            running.decrementAndGet();
            completed.incrementAndGet();
        }
    }

    int completed() {
        return completed.get();
    }

    int maxRunning() {
        return maxRunning.get();
    }
}

```

Вывод:

```text
завершено задач: 50
максимум одновременно: 50
```

Число одновременно работающих задач зависит от запуска.

![Пятьдесят задач стартуют сразу и перегружают внешний ресурс](images/lesson04-without-limit.png)

*Без ограничения все задачи стартуют вместе и перегружают ресурс.*

Задачи в этом примере создаёт помощник `ConcurrencyMeter`. Он считает, сколько задач работало одновременно. Помощник лежит в `src/test/java/ru/interview/loom/lessons/ConcurrencyMeter.java`.

<a id="lesson04-permit-v-semaphore"></a>
### **permit** в `Semaphore`

`Semaphore` хранит набор **permits**.

- Поток берёт **permit** методом `acquire()`.
- Он возвращает **permit** методом `release()`.
- Если **permits** нет, поток ждёт.
- Для **virtual thread** это ожидание дёшево.

Пять **permits** значат, что одновременно работают не больше пяти задач.

```java
public static void main(String[] args) {
    Semaphore permits = new Semaphore(5);
    ConcurrencyMeter meter = new ConcurrencyMeter();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int index = 0; index < 50; index++) {
            executor.submit(() -> {
                permits.acquire();
                try {
                    meter.runTask(Duration.ofMillis(30));
                } finally {
                    permits.release();
                }
                return null;
            });
        }
    }

    System.out.println("завершено задач: " + meter.completed());
    System.out.println("максимум одновременно: " + meter.maxRunning());
}

static final class ConcurrencyMeter {
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger maxRunning = new AtomicInteger();
    private final AtomicInteger completed = new AtomicInteger();

    void runTask(Duration pause) throws InterruptedException {
        int now = running.incrementAndGet();
        maxRunning.accumulateAndGet(now, Math::max);
        try {
            Thread.sleep(pause);
        } finally {
            running.decrementAndGet();
            completed.incrementAndGet();
        }
    }

    int completed() {
        return completed.get();
    }

    int maxRunning() {
        return maxRunning.get();
    }
}

```

Вывод:

```text
завершено задач: 50
максимум одновременно: 5
```

Максимум одновременно работающих задач зависит от запуска, но не превышает пяти.

Все пятьдесят задач выполнятся, но не больше пяти сразу.

![Semaphore с пятью permits пропускает не больше пяти задач сразу](images/lesson04-semaphore-permits.png)

*`Semaphore` пропускает только столько задач, сколько есть **permits**.*

<a id="lesson04-release-v-finally"></a>
### `release` в `finally`

Метод `release()` всегда пишут в блоке `finally`. Если задача упадёт, **permit** всё равно вернётся. Без `finally` потерянные **permits** со временем остановят все потоки.

```java
public static void main(String[] args) throws InterruptedException {
    Semaphore permits = new Semaphore(1);
    permits.acquire();
    try {
        throw new IllegalStateException("задача упала");
    } catch (IllegalStateException error) {
        System.out.println("задача упала: " + error.getMessage());
    } finally {
        permits.release();
    }

    System.out.println("свободных permits: " + permits.availablePermits());
}
```

Вывод:

```text
задача упала: задача упала
свободных permits: 1
```

<a id="lesson04-tryacquire-s-timeout"></a>
### `tryAcquire` с **timeout**

Ждать **permit** можно ограниченное время. Метод `tryAcquire` с **timeout** возвращает `false`, если **permit** не нашлось.

```java
public static void main(String[] args) throws InterruptedException {
    Semaphore permits = new Semaphore(1);
    permits.acquire();

    boolean acquired = permits.tryAcquire(100, TimeUnit.MILLISECONDS);
    System.out.println("permit получен, пока он занят: " + acquired);

    permits.release();
    System.out.println("permit получен после release(): " + permits.tryAcquire(100, TimeUnit.MILLISECONDS));
}
```

Вывод:

```text
permit получен, пока он занят: false
permit получен после release(): true
```

После `release()` **permit** снова доступен.

<a id="lesson04-ozhidanie-deshevoe"></a>
### Ожидание дешёвое

Тысяча потоков может ждать десять **permits**. Девятьсот девяносто потоков стоят в очереди, и ни один из них не занимает **OS thread**.

```java
public static void main(String[] args) {
    Semaphore permits = new Semaphore(10);
    ConcurrencyMeter meter = new ConcurrencyMeter();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int index = 0; index < 1_000; index++) {
            executor.submit(() -> {
                permits.acquire();
                try {
                    meter.runTask(Duration.ofMillis(20));
                } finally {
                    permits.release();
                }
                return null;
            });
        }
    }

    System.out.println("завершено задач: " + meter.completed());
    System.out.println("максимум одновременно: " + meter.maxRunning());
}

static final class ConcurrencyMeter {
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger maxRunning = new AtomicInteger();
    private final AtomicInteger completed = new AtomicInteger();

    void runTask(Duration pause) throws InterruptedException {
        int now = running.incrementAndGet();
        maxRunning.accumulateAndGet(now, Math::max);
        try {
            Thread.sleep(pause);
        } finally {
            running.decrementAndGet();
            completed.incrementAndGet();
        }
    }

    int completed() {
        return completed.get();
    }

    int maxRunning() {
        return maxRunning.get();
    }
}

```

Вывод:

```text
завершено задач: 1000
максимум одновременно: 10
```

Максимум одновременно работающих задач зависит от запуска, но не превышает десяти.

![Девятьсот девяносто virtual threads ждут десять permits и не занимают OS thread](images/lesson04-waiting-is-cheap.png)

*Ожидание **permit** не занимает **OS thread**.*

<a id="lesson04-semaphore-i-thread-pool"></a>
### `Semaphore` и **thread pool**

Руководство Oracle объясняет, что `Semaphore` и **thread pool** устроены одинаково. И там и там образуется очередь.

- В **thread pool** ждут задачи.
- У `Semaphore` ждут сами **virtual threads**.

Если ресурс уже защищён **thread pool**, например **connection pool** к базе, добавлять `Semaphore` сверху не нужно. **connection pool** сам работает как `Semaphore`.

В проекте loom-aggregator эта тема стоит в задании 4 из файла `TASKS.md`. Биржа принимает только два одновременных запроса. Для задания 4 нужен именно `Semaphore` в `ExternalServicesClient.stockQuote`.

[↑ К оглавлению](#toc)

<a id="lesson04-vyvody"></a>
## Выводы

- **virtual threads** можно создавать сколько угодно, но внешний ресурс всё равно нужно ограничивать.
- Для ограничения нагрузки вместо **thread pool** берут `Semaphore`.
- Поток берёт **permit** методом `acquire()` и обязан вернуть его в `finally`.
- Ожидание **permit** для **virtual thread** дёшево и не занимает **OS thread**.
- Если ресурс уже ограничен своим **thread pool**, второй `Semaphore` сверху не нужен.

[↑ К оглавлению](#toc)

<a id="lesson04-ssylki"></a>
## Ссылки

- [Руководство Oracle, раздел об ограничении параллелизма через Semaphore](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса Semaphore](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Semaphore.html)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)

[↑ К оглавлению](#toc)

<a id="lesson04-primer-v-testakh"></a>
## Пример в тестах

Примеры лежат в классе `Lesson04ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson04/examples/Lesson04ExamplesTest.java`.

Тесты идут в порядке теории. Это `withoutLimitManyTasksRunTogether`, `semaphoreKeepsAtMostFiveTasksRunning`, `releaseInFinallyReturnsPermitAfterFailure`, `tryAcquireWithTimeoutGivesUpWhenNoPermits` и `thousandWaitingThreadsAreFine`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson04.examples.Lesson04ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

[↑ К оглавлению](#toc)

<a id="lesson04-zadanie"></a>
## Задание

Нужно написать класс `LimitedRunner`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson04/LimitedRunner.java`.

Метод `runAll` принимает список задач и лимит. Он выполняет каждую задачу в своём **virtual thread**. Одновременно работает не больше задач, чем разрешает лимит. Метод возвращается, когда все задачи закончились.

Если одна задача бросила исключение, остальные задачи всё равно должны выполниться. Для этого возвращайте **permit** в блоке `finally`.

Тест задания называется `Lesson04ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson04/Lesson04ExerciseTest.java`. Тест с упавшей задачей зависнет, если **permit** не вернётся. Поэтому у него стоит ограничение времени в десять секунд.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson04.Lesson04ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson04ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.

[↑ К оглавлению](#toc)
