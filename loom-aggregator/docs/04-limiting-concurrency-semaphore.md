# Урок 4. Ограничение параллелизма через `Semaphore`

После урока вы сможете ограничить число одновременных обращений к ресурсу и обойтись при этом без **thread pool**.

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
  - [Ситуация](#lesson04-zadanie-situatsiya)
  - [Что нужно написать](#lesson04-zadanie-chto-napisat)
  - [Как проверить](#lesson04-zadanie-kak-proverit)
  - [Подсказка](#lesson04-zadanie-podskazka)

<a id="lesson04-teoriya"></a>
## Теория

<a id="lesson04-zachem-ogranichenie-esli-virtual-threads-deshevye"></a>
### Зачем ограничение, если **virtual threads** дешёвые

**virtual threads** можно создавать в любом количестве. Но внешний ресурс не выдержит любого количества запросов. База данных, биржа или чужой сервис принимают только ограниченное число одновременных запросов.

Раньше **thread pool** решал две задачи сразу.

- Он управлял потоками и использовал их повторно.
- Своим размером он заодно ограничивал нагрузку на ресурс.

С **virtual threads** **thread pool** не нужен, но ограничение нагрузки по-прежнему нужно. Для ограничения есть отдельный инструмент. Это класс `Semaphore`.

<a id="lesson04-chto-byvaet-bez-ogranicheniya"></a>
### Что бывает без ограничения

Сначала посмотрим, что происходит без ограничения. Пример запускает пятьдесят задач через `Executors.newVirtualThreadPerTaskExecutor()`. Все задачи стартуют почти одновременно и работают одновременно.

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

Задачи в этом примере выполняет помощник `ConcurrencyMeter`. Он считает, сколько задач работало одновременно. Помощник лежит в файле `src/test/java/ru/interview/loom/lessons/ConcurrencyMeter.java`.

<a id="lesson04-permit-v-semaphore"></a>
### **permit** в `Semaphore`

Класс `Semaphore` объявлен в пакете `java.util.concurrent` и существует с Java 5. Javadoc описывает его так: «A counting semaphore. Conceptually, a semaphore maintains a set of permits. Each acquire blocks if necessary until a permit is available, and then takes it. Each release adds a permit, potentially releasing a blocking acquirer».

**permit** это разрешение на работу с ресурсом. Javadoc уточняет, что настоящих объектов **permit** нет: «no actual permit objects are used; the Semaphore just keeps a count of the number available and acts accordingly». Значит, `Semaphore` хранит только счётчик свободных **permits**.

- Конструктор `Semaphore(int permits)` задаёт начальное число **permits**.
- Метод `acquire()` берёт один **permit**. Если свободных **permits** нет, поток ждёт.
- Метод `release()` возвращает один **permit**. Если кто-то ждёт, один из ожидающих потоков получает этот **permit**.

Реализация лежит в том же классе `Semaphore`. Работу выполняет вложенный класс `Semaphore.Sync`, который наследует `AbstractQueuedSynchronizer` из пакета `java.util.concurrent.locks`.

```java
public void acquire() throws InterruptedException {
    sync.acquireSharedInterruptibly(1);
}

public void release() {
    sync.releaseShared(1);
}
```

- Метод `acquire()` просит у `Sync` один **permit**.
- Метод `release()` возвращает в `Sync` один **permit**.
- Если **permit** нет, `AbstractQueuedSynchronizer` ставит поток в очередь и вызывает `LockSupport.park()`. Для **virtual thread** это означает **unmount**, поэтому ожидание дёшево.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `acquire` в выражении `permits.acquire()` и нажми `Ctrl+B`. IDEA откроет класс `Semaphore` из исходников JDK.

Пример создаёт `Semaphore` с пятью **permits**. Значит, одновременно работают не больше пяти задач.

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

Все пятьдесят задач выполнятся, но одновременно работают не больше пяти задач.

![Semaphore с пятью permits пропускает не больше пяти задач сразу](images/lesson04-semaphore-permits.png)

*`Semaphore` пропускает только столько задач, сколько есть **permits**.*

Итак, мы ограничили число одновременных задач классом `Semaphore` из пакета `java.util.concurrent`. Метод `acquire()` берёт **permit**, метод `release()` возвращает его, а очередь ожидания ведёт `AbstractQueuedSynchronizer`.

<a id="lesson04-release-v-finally"></a>
### `release` в `finally`

Метод `release()` всегда вызывают в блоке `finally`. Причина в том, что `Semaphore` не знает, какой поток взял **permit**. Javadoc говорит об этом так: «There is no requirement that a thread that releases a permit must have acquired that permit by calling acquire. Correct usage of a semaphore is established by programming convention in the application».

- Если задача упадёт с исключением, блок `finally` всё равно выполнится и вернёт **permit**.
- Без `finally` упавшая задача не вернёт **permit**.
- Потерянные **permits** со временем закончатся, и тогда все потоки остановятся в `acquire()`.

Число свободных **permits** показывает метод `availablePermits()` того же класса `Semaphore`.

Пример берёт **permit**, бросает исключение и возвращает **permit** в `finally`.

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

Итак, мы вернули **permit** методом `release()` в блоке `finally`. Метод `availablePermits()` класса `Semaphore` показал, что **permit** не потерялся.

![Без finally permit Semaphore теряется после исключения, с finally release() возвращает permit](images/lesson04-release-in-finally.png)

*Если задача в **virtual thread** упала до `release()`, **permit** потерян, и свободных **permits** становится меньше навсегда. `release()` в `finally` возвращает **permit** даже при исключении.*

<a id="lesson04-tryacquire-s-timeout"></a>
### `tryAcquire` с **timeout**

Иногда ждать **permit** без ограничения нельзя. Тогда используют метод `tryAcquire(long timeout, TimeUnit unit)` класса `Semaphore`. Javadoc описывает результат так: «true if a permit was acquired and false if the waiting time elapsed before a permit was acquired».

- Метод ждёт **permit** не дольше `timeout`.
- Если **permit** освободился, метод забирает его и возвращает `true`.
- Если время вышло, метод возвращает `false`.

Внутри метод вызывает `sync.tryAcquireSharedNanos(1, unit.toNanos(timeout))`. Ожидание с ограничением времени тоже идёт через `AbstractQueuedSynchronizer`.

Пример занимает единственный **permit** и пробует взять его ещё раз.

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

После вызова `release()` **permit** снова доступен, и `tryAcquire` возвращает `true`.

Итак, мы ограничили время ожидания методом `tryAcquire(long timeout, TimeUnit unit)` класса `Semaphore`. Метод вернул `false`, пока **permit** был занят, и `true` после `release()`.

![tryAcquire с timeout 100 мс возвращает true, если permit освободился вовремя, и false, если срок истёк](images/lesson04-tryacquire-timeout.png)

*`tryAcquire` ждёт **permit** не дольше **timeout**. Если **permit** освободился вовремя, метод возвращает `true`. Если срок истёк, метод возвращает `false`, и **virtual thread** уходит без **permit**.*

<a id="lesson04-ozhidanie-deshevoe"></a>
### Ожидание дешёвое

Ожидание **permit** для **virtual thread** стоит дёшево. Причина в том, что ожидание в `acquire()` доходит до `LockSupport.park()`, и **virtual thread** выполняет **unmount**.

Пример запускает тысячу потоков, которые делят десять **permits**. Девятьсот девяносто потоков стоят в очереди, и ни один из них не занимает **OS thread**.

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

Итак, тысяча **virtual threads** ждала в методе `acquire()` класса `Semaphore`. Ожидающие потоки выполнили **unmount** и не заняли **OS threads**.

<a id="lesson04-semaphore-i-thread-pool"></a>
### `Semaphore` и **thread pool**

Руководство Oracle объясняет, что `Semaphore` и **thread pool** устроены одинаково. В обоих случаях образуется очередь.

- В **thread pool** в очереди ждут задачи.
- У `Semaphore` в очереди ждут сами **virtual threads**.

Отсюда следует практическое правило. Если ресурс уже защищён своим пулом, например **connection pool** к базе данных, добавлять `Semaphore` сверху не нужно. **connection pool** сам работает как `Semaphore`.

В проекте loom-aggregator эта тема стоит в задании 4 из файла `TASKS.md`. Биржа принимает только два одновременных запроса. Для задания 4 нужен именно `Semaphore` в методе `ExternalServicesClient.stockQuote`.

[↑ К оглавлению](#toc)

<a id="lesson04-vyvody"></a>
## Выводы

- **virtual threads** можно создавать в любом количестве, но нагрузку на внешний ресурс всё равно нужно ограничивать.
- Для ограничения нагрузки вместо **thread pool** берут класс `Semaphore` из пакета `java.util.concurrent`.
- Поток берёт **permit** методом `acquire()` и обязан вернуть его методом `release()` в блоке `finally`.
- Метод `tryAcquire` с **timeout** ждёт **permit** ограниченное время и возвращает `false`, если время вышло.
- Ожидание **permit** для **virtual thread** дёшево и не занимает **OS thread**.
- Если ресурс уже ограничен своим пулом, второй `Semaphore` сверху не нужен.

[↑ К оглавлению](#toc)

<a id="lesson04-ssylki"></a>
## Ссылки

- [Руководство Oracle, раздел об ограничении параллелизма через Semaphore](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса Semaphore](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Semaphore.html)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)

[↑ К оглавлению](#toc)

<a id="lesson04-primer-v-testakh"></a>
## Пример в тестах

Примеры этого урока лежат в классе `Lesson04ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson04/examples/Lesson04ExamplesTest.java`.

Тесты идут в том же порядке, что и разделы теории. Это `withoutLimitManyTasksRunTogether`, `semaphoreKeepsAtMostFiveTasksRunning`, `releaseInFinallyReturnsPermitAfterFailure`, `tryAcquireWithTimeoutGivesUpWhenNoPermits` и `thousandWaitingThreadsAreFine`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson04.examples.Lesson04ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

[↑ К оглавлению](#toc)

<a id="lesson04-zadanie"></a>
## Задание

<a id="lesson04-zadanie-situatsiya"></a>
### Ситуация

Урок 4 показал, что **virtual threads** дешёвые, но внешний сервис может принимать только ограниченное число одновременных запросов. Чтобы не перегрузить сервис, число одновременно работающих задач ограничивают через `Semaphore`.

В задании вы пишете один класс. Класс получает список задач и лимит. Он запускает каждую задачу в своём **virtual thread**. Одновременно работает не больше задач, чем разрешает лимит.

<a id="lesson04-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать один класс `LimitedRunner`. Он лежит в файле `src/main/java/ru/interview/loom/lessons/lesson04/LimitedRunner.java`. Пакет класса `ru.interview.loom.lessons.lesson04`.

Метод `public void runAll(List<Runnable> tasks, int limit) throws InterruptedException` должен делать следующее.

- Метод выполняет каждую задачу из `tasks` в своём **virtual thread**.
- Одновременно работает не больше `limit` задач. Для этого нужен `Semaphore`.
- Метод возвращается, когда все задачи закончились.
- Если одна задача бросила исключение, остальные задачи всё равно выполняются. **permit** при этом нужно вернуть в блоке `finally`.
- Исключение упавшей задачи метод наружу не выбрасывает.

Другие классы и тесты менять не нужно.

<a id="lesson04-zadanie-kak-proverit"></a>
### Как проверить

Тест называется `Lesson04ExerciseTest`. Он лежит в файле `src/test/java/ru/interview/loom/lessons/lesson04/Lesson04ExerciseTest.java`.

Тест использует двух помощников из папки `src/test/java/ru/interview/loom/lessons/`. Писать их не нужно.

- Помощник `ConcurrencyMeter` считает, сколько задач работало одновременно.
- Помощник `VirtualThreadAudit` запоминает, в каком потоке выполнилась задача.

Тест состоит из пяти проверок.

- Сорок задач по тридцать миллисекунд идут с лимитом `4`. Все сорок задач должны завершиться. Одновременно не должно работать больше четырёх задач.
- Те же сорок задач должны работать параллельно. Одновременно должны работать не меньше двух задач. Так тест ловит решение, которое запускает задачи по одной.
- Каждая из двух задач должна выполниться в **virtual thread**.
- Первая из трёх задач бросает исключение, а лимит равен `1`. Все три задачи должны выполниться. Если **permit** не вернулся, остальные задачи зависнут. Поэтому у этой проверки есть ограничение времени в десять секунд.
- Для пустого списка метод должен сразу вернуться.

Пока заготовка не написана, тест падает. Это нормально.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson04.Lesson04ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson04ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.

<a id="lesson04-zadanie-podskazka"></a>
### Подсказка

Нужные приёмы показаны в теории этого урока. Смотрите разделы «**permit** в `Semaphore`» и «`release` в `finally`».

Чтобы дождаться всех задач, закройте **executor** так же, как в уроке 2.

[↑ К оглавлению](#toc)
