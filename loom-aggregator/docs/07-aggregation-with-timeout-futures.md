# Урок 7. Агрегация нескольких вызовов с общим **timeout**

После урока вы сможете собрать результаты нескольких параллельных вызовов в один ответ и уложить их в общий **timeout**. Вы увидите, какую работу при этом приходится делать вручную. Это подготовка к уроку 8.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson07-teoriya)
  - [Зачем агрегатор](#lesson07-zachem-agregator)
  - [submit и Future](#lesson07-submit-i-future)
  - [Параллельные вызовы](#lesson07-parallelnye-vyzovy)
  - [timeout и work leak](#lesson07-timeout-i-work-leak)
  - [cancel и interrupt](#lesson07-cancel-i-interrupt)
  - [Ошибка вызова](#lesson07-oshibka-vyzova)
  - [Общий timeout считают вручную](#lesson07-obshchiy-timeout-schitayut-vruchnuyu)
- [Выводы](#lesson07-vyvody)
- [Ссылки](#lesson07-ssylki)
- [Пример в тестах](#lesson07-primer-v-testakh)
- [Задание](#lesson07-zadanie)
  - [Ситуация](#lesson07-zadanie-situatsiya)
  - [Что нужно написать](#lesson07-zadanie-chto-napisat)
  - [Как проверить](#lesson07-zadanie-kak-proverit)
  - [Подсказка](#lesson07-zadanie-podskazka)

<a id="lesson07-teoriya"></a>
## Теория

<a id="lesson07-zachem-agregator"></a>
### Зачем агрегатор

Агрегатор делает несколько независимых вызовов и собирает один ответ. В проекте loom-aggregator это курс валюты, котировка биржи и новости.

- Если вызывать их по очереди, время ответа равно сумме.
- Если вызывать параллельно, время ответа равно самому медленному вызову.

<a id="lesson07-submit-i-future"></a>
### `submit` и `Future`

Параллельный запуск с **virtual threads** простой. Метод `submit` запускает задачу в новом **virtual thread** и сразу возвращает `Future`. Метод `get()` ждёт результат.

```java
public static void main(String[] args) throws Exception {
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        Future<String> rate = executor.submit(() -> sleeping("курс", Duration.ofMillis(100)));

        System.out.println("результат: " + rate.get());
    }
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
результат: курс
```

Вызовы в этом уроке создаёт помощник `CallProbe`. Он лежит в `src/test/java/ru/interview/loom/lessons/CallProbe.java`.

- Вызов `sleeping` спит заданное время и возвращает результат.
- Вызов `failingAfter` спит и потом бросает исключение.
- Если сон прервали, вызов запоминает это.

<a id="lesson07-parallelnye-vyzovy"></a>
### Параллельные вызовы

Три вызова по триста миллисекунд идут параллельно. Всё занимает около трёхсот миллисекунд, а не девятисот.

```java
public static void main(String[] args) throws Exception {
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        long startedAt = System.nanoTime();
        Future<String> rate = executor.submit(() -> sleeping("курс", Duration.ofMillis(300)));
        Future<String> quote = executor.submit(() -> sleeping("котировка", Duration.ofMillis(300)));
        Future<String> news = executor.submit(() -> sleeping("новости", Duration.ofMillis(300)));

        System.out.println("результаты: " + List.of(rate.get(), quote.get(), news.get()));
        System.out.println("время, мс: " + Duration.ofNanos(System.nanoTime() - startedAt).toMillis());
    }
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
результаты: [курс, котировка, новости]
время, мс: 316
```

Время зависит от машины.

![Три параллельных вызова занимают около 300 мс, а не 900](images/lesson07-parallel-calls.png)

*Три параллельных вызова занимают время самого медленного, а не сумму.*

<a id="lesson07-timeout-i-work-leak"></a>
### **timeout** и **work leak**

Теперь **timeout**. Метод `get` с **timeout** бросает `TimeoutException`, если результат не успел.

Тут есть ловушка. `TimeoutException` не останавливает задачу. Задача продолжает работать в фоне и доработает сама. Это **work leak**.

```java
public static void main(String[] args) throws Exception {
    AtomicBoolean finished = new AtomicBoolean();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        Future<String> slow = executor.submit(() -> {
            String result = sleeping("готово", Duration.ofMillis(500));
            finished.set(true);
            return result;
        });

        try {
            slow.get(100, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            System.out.println("get с timeout: " + timeout.getClass().getSimpleName());
        }
        System.out.println("задача завершена к этому моменту: " + finished.get());
        // Задачу никто не отменял, она доработает сама. Это и есть утечка работы
        System.out.println("slow.get() позже вернул: " + slow.get());
    }
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
get с timeout: TimeoutException
задача завершена к этому моменту: false
slow.get() позже вернул: готово
```

![TimeoutException не останавливает задачу, она дорабатывает сама, это work leak](images/lesson07-timeout-leaks.png)

*Исключение по **timeout** не отменяет задачу, и возникает **work leak**.*

<a id="lesson07-cancel-i-interrupt"></a>
### `cancel` и **interrupt**

Чтобы остановить задачу, её нужно отменить. Метод `cancel(true)` делает **interrupt** потока задачи. Задача получает `InterruptedException` в **blocking** вызове.

```java
public static void main(String[] args) throws Exception {
    CountDownLatch interrupted = new CountDownLatch(1);
    ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    Future<String> slow = executor.submit(() -> {
        try {
            return sleeping("поздно", Duration.ofSeconds(10));
        } catch (InterruptedException error) {
            interrupted.countDown();
            throw error;
        }
    });
    Thread.sleep(100);

    slow.cancel(true);

    System.out.println("isCancelled(): " + slow.isCancelled());
    System.out.println("задача получила interrupt: " + interrupted.await(2, java.util.concurrent.TimeUnit.SECONDS));
    executor.shutdownNow();
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
isCancelled(): true
задача получила interrupt: true
```

Если нужно остановить все задачи сразу, есть `shutdownNow()`. Он делает **interrupt** всем выполняющимся задачам **executor**.

```java
public static void main(String[] args) throws Exception {
    CountDownLatch interrupted = new CountDownLatch(1);
    ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    executor.submit(() -> {
        try {
            return sleeping("первый", Duration.ofSeconds(10));
        } catch (InterruptedException error) {
            interrupted.countDown();
            throw error;
        }
    });
    Thread.sleep(100);

    executor.shutdownNow();

    System.out.println("задача получила interrupt: " + interrupted.await(2, TimeUnit.SECONDS));
}

static String sleeping(String result, Duration pause) throws InterruptedException {
    Thread.sleep(pause);
    return result;
}

```

Вывод:

```text
задача получила interrupt: true
```

<a id="lesson07-oshibka-vyzova"></a>
### Ошибка вызова

Сбой вызова приходит из `get()` как `ExecutionException`. Настоящая причина лежит в `getCause()`.

```java
public static void main(String[] args) throws Exception {
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        Future<String> broken = executor.submit(() -> {
            Thread.sleep(Duration.ofMillis(10));
            throw new IllegalStateException("биржа недоступна");
        });

        try {
            broken.get();
        } catch (ExecutionException error) {
            System.out.println("исключение из get(): " + error.getClass().getSimpleName());
            System.out.println("причина: " + error.getCause().getClass().getSimpleName());
            System.out.println("сообщение причины: " + error.getCause().getMessage());
        }
    }
}
```

Вывод:

```text
исключение из get(): ExecutionException
причина: IllegalStateException
сообщение причины: биржа недоступна
```

<a id="lesson07-obshchiy-timeout-schitayut-vruchnuyu"></a>
### Общий **timeout** считают вручную

У `Future` нет общего **timeout**. **timeout** задаётся на каждый `get`. Поэтому общий **timeout** считают вручную.

- Берут момент **deadline**.
- Перед каждым `get` вычисляют остаток времени.
- Остаток может стать нулём или отрицательным.
- Для уже готового результата это не мешает, `get` вернёт его сразу.

```java
public static void main(String[] args) throws Exception {
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        Future<String> quick = executor.submit(() -> "быстро");
        Thread.sleep(100);

        // Остаток общего времени может стать нулём. Готовый результат всё равно отдаётся
        System.out.println("get(0): " + quick.get(0, TimeUnit.MILLISECONDS));
    }
}
```

Вывод:

```text
get(0): быстро
```

![Общий deadline считают вручную, опоздавшие задачи прерывают через cancel](images/lesson07-shared-deadline.png)

*Общий **deadline** считают вручную, а опоздавшие задачи останавливают через **interrupt**.*

Задание этого урока собирает всё вместе. Нужно запустить вызовы, считать общий остаток, при **timeout** сделать **interrupt** всему незавершённому и честно сообщить об ошибке вызова.

Так сделан класс `FutureReportService` в проекте. В режиме `wait` **executor** закрывается через `close()` и ждёт все задачи, даже ненужные. В режиме `leak` задачи переживают запрос. Тесты `futuresWaitForUselessSubtasks` и `futuresLeakWorkAfterResponse` в `ReportScenariosTest` показывают оба поведения.

[↑ К оглавлению](#toc)

<a id="lesson07-vyvody"></a>
## Выводы

- Несколько вызовов в **virtual threads** через `Future` занимают время самого медленного вызова, а не сумму.
- `get` с **timeout** бросает `TimeoutException`, но не останавливает задачу. Это **work leak**.
- Чтобы остановить задачу, нужен `cancel(true)` или `shutdownNow()`. Оба делают **interrupt**.
- Общего **timeout** у `Future` нет. Его считают вручную по остатку до **deadline**.
- Ошибка вызова приходит из `get()` как `ExecutionException`, а причина лежит в `getCause()`.

[↑ К оглавлению](#toc)

<a id="lesson07-ssylki"></a>
## Ссылки

- [Javadoc интерфейса ExecutorService](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/ExecutorService.html)
- [Javadoc интерфейса Future](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Future.html)
- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle по virtual threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

[↑ К оглавлению](#toc)

<a id="lesson07-primer-v-testakh"></a>
## Пример в тестах

Примеры лежат в классе `Lesson07ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson07/examples/Lesson07ExamplesTest.java`.

Тесты идут в порядке теории. Это `submitReturnsFutureAndGetWaitsForResult`, `parallelCallsTakeAsLongAsTheSlowestOne`, `getWithTimeoutThrowsButTaskKeepsRunning`, `cancelWithInterruptStopsTask`, `shutdownNowInterruptsEveryRunningTask`, `failureOfCallIsWrappedIntoExecutionException` и `getOfCompletedFutureIgnoresZeroTimeout`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson07.examples.Lesson07ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

[↑ К оглавлению](#toc)

<a id="lesson07-zadanie"></a>
## Задание

<a id="lesson07-zadanie-situatsiya"></a>
### Ситуация

В проекте loom-aggregator отчёт собирается из нескольких внешних вызовов. Вызовы идут одновременно. Ответ нужно отдать не позже общего срока.

Урок 7 показал, как это сделать на `ExecutorService` и `Future`. Общего **timeout** у `Future` нет, его считают вручную по остатку до **deadline**. Вызов, который опоздал, продолжает работать, пока ему не сделают **interrupt**. Это **work leak**.

В задании вы пишете класс `TimedAggregator`. Он принимает вызовы и общий **timeout**. Вызовы здесь представлены типом `Callable<String>`. Каждый вызов возвращает строку.

<a id="lesson07-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать один класс `TimedAggregator`. Он лежит в `src/main/java/ru/interview/loom/lessons/lesson07/TimedAggregator.java`. Пакет `ru.interview.loom.lessons.lesson07`.

Метод `public List<String> collectAll(List<Callable<String>> calls, Duration timeout) throws InterruptedException, ExecutionException, TimeoutException` должен делать следующее.

- Он запускает все вызовы одновременно в **virtual threads**.
- Он возвращает результаты в порядке вызовов.
- **timeout** общий на все вызовы, а не на каждый вызов отдельно.
- Если время вышло, он бросает `TimeoutException`.
- Перед выходом из метода все незавершённые вызовы получают **interrupt**.
- Если вызов завершился ошибкой, он бросает `ExecutionException`.
- Для пустого списка он возвращает пустой список.

Другие классы и тесты менять не нужно.

<a id="lesson07-zadanie-kak-proverit"></a>
### Как проверить

Тест называется `Lesson07ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson07/Lesson07ExerciseTest.java`.

Тест использует двух помощников из папки `src/test/java/ru/interview/loom/lessons/`. Помощник `CallProbe` делает вызовы, которые спят заданное время, а потом возвращают строку или бросают ошибку. Помощник `InterruptionWatch` запоминает, что спящий вызов получил **interrupt**. Писать их не нужно.

Тест состоит из пяти проверок.

- Три вызова спят по триста миллисекунд, **timeout** три секунды. Результаты должны прийти в порядке `курс`, `котировка`, `новости`. Метод должен вернуться быстрее чем за семьсот миллисекунд. Это значит, что вызовы шли одновременно.
- Один вызов спит пятьдесят миллисекунд, другой десять секунд, **timeout** пятьсот миллисекунд. Метод должен бросить `TimeoutException` и вернуться быстрее трёх секунд. Медленный вызов должен получить **interrupt** в течение двух секунд.
- Один вызов спит пятьсот миллисекунд, другой одну секунду, **timeout** семьсот миллисекунд. Метод должен бросить `TimeoutException`. Так тест ловит решение, где каждый вызов ждёт свой полный **timeout**.
- Один вызов падает с `IllegalStateException`. Метод должен бросить `ExecutionException` с этой причиной.
- Для пустого списка метод должен вернуть пустой список.

Пока заготовка не написана, тест падает. Это нормально.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson07.Lesson07ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson07ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все пять тестов зелёные.

<a id="lesson07-zadanie-podskazka"></a>
### Подсказка

Нужные приёмы показаны в теории этого урока. Смотрите разделы «`cancel` и **interrupt**» и «Общий **timeout** считают вручную».

Посчитайте момент **deadline** один раз перед ожиданием. Перед каждым `get` вычисляйте остаток до **deadline**. Остаток передавайте в `get` как **timeout**. **interrupt** всем вызовам сделайте через `cancel(true)` в блоке `finally`.

Закрывайте **executor** после `cancel(true)`. Иначе `close` будет ждать медленные вызовы.

[↑ К оглавлению](#toc)
