# Урок 7. Агрегация нескольких вызовов с общим **timeout**

После урока вы сможете собрать результаты нескольких параллельных вызовов в один ответ и уложить их в общий **timeout**. Вы также увидите, какую работу при этом приходится делать вручную. Этот урок готовит к уроку 8.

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

Агрегатор это код, который делает несколько независимых вызовов и собирает из их результатов один ответ. В проекте loom-aggregator агрегатор запрашивает курс валюты, котировку биржи и новости.

- Если делать вызовы по очереди, время ответа равно сумме времени всех вызовов.
- Если делать вызовы параллельно, время ответа равно времени самого медленного вызова.

<a id="lesson07-submit-i-future"></a>
### `submit` и `Future`

С **virtual threads** параллельный запуск устроен просто. Задачу передают в **executor** методом `submit`, а результат получают через `Future`.

Метод `submit(Callable<T> task)` объявлен в интерфейсе `java.util.concurrent.ExecutorService`. Javadoc описывает его результат так: «a Future representing pending completion of the task».

- В **executor** из `Executors.newVirtualThreadPerTaskExecutor()` метод `submit` запускает задачу в новом **virtual thread**.
- Метод сразу возвращает `Future` и не ждёт завершения задачи.
- Реализация лежит в классе `ThreadPerTaskExecutor`. Метод создаёт объект `ThreadBoundFuture`, берёт у него поток и запускает этот поток.

`Future` это интерфейс из пакета `java.util.concurrent`. Он существует с Java 5. Метод `get()` этого интерфейса ждёт результат. Javadoc описывает его так: «Waits if necessary for the computation to complete, and then retrieves its result».

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `submit` и нажми `Ctrl+Alt+B`, затем выбери класс `ThreadPerTaskExecutor`. Класс `ThreadBoundFuture` вложен в этот же класс и наследует `FutureTask`.

Пример запускает один вызов и читает его результат через `get()`.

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

Вызовы в этом уроке создаёт помощник `CallProbe`. Он лежит в файле `src/test/java/ru/interview/loom/lessons/CallProbe.java`.

- Вызов `sleeping` спит заданное время и возвращает результат.
- Вызов `failingAfter` спит и потом бросает исключение.
- Если сон прервали, вызов запоминает это.

Итак, мы запустили вызов методом `submit` интерфейса `ExecutorService` и получили результат методом `get()` интерфейса `Future`.

<a id="lesson07-parallelnye-vyzovy"></a>
### Параллельные вызовы

Теперь запустим три вызова по триста миллисекунд параллельно. Каждый вызов `submit` сразу возвращает `Future`, поэтому все три вызова работают одновременно. Вся работа занимает около трёхсот миллисекунд, а не девятисот.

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

Итак, мы запустили три вызова тремя вызовами `submit` и только потом ждали результаты через `get()`. Поэтому общее время равно времени самого медленного вызова.

<a id="lesson07-timeout-i-work-leak"></a>
### **timeout** и **work leak**

Теперь добавим **timeout**. Для этого у интерфейса `Future` есть метод `get(long timeout, TimeUnit unit)`. Javadoc описывает его так: «Waits if necessary for at most the given time for the computation to complete, and then retrieves its result, if available». Если результат не готов вовремя, метод бросает `TimeoutException`.

Здесь есть ловушка.

- `TimeoutException` означает только то, что вызывающий поток перестал ждать.
- Задача при этом не останавливается. Она продолжает работать в фоне и доработает до конца.
- Такая ситуация называется **work leak**. Работа продолжается, хотя её результат уже никому не нужен.

Пример ждёт задачу сто миллисекунд, хотя задача работает пятьсот миллисекунд.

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

Итак, метод `get(long timeout, TimeUnit unit)` интерфейса `Future` бросил `TimeoutException`, но задача доработала до конца. Это и есть **work leak**.

<a id="lesson07-cancel-i-interrupt"></a>
### `cancel` и **interrupt**

Чтобы остановить задачу, её нужно отменить. Для этого у интерфейса `Future` есть метод `cancel(boolean mayInterruptIfRunning)`. Javadoc описывает его так: «Attempts to cancel execution of this task». Про параметр Javadoc говорит: «true if the thread executing this task should be interrupted (if the thread is known to the implementation); otherwise, in-progress tasks are allowed to complete».

- Вызов `cancel(true)` делает **interrupt** потока задачи.
- Задача получает `InterruptedException` в **blocking** вызове, например в `Thread.sleep`.
- После отмены метод `isCancelled()` возвращает `true`.

Реализация лежит в классе `java.util.concurrent.FutureTask`. Метод `cancel` берёт поток задачи из поля `runner` и вызывает у него `interrupt()`.

```java
if (mayInterruptIfRunning) {
    try {
        Thread t = runner;
        if (t != null)
            t.interrupt();
    } finally { // final state
        STATE.setRelease(this, INTERRUPTED);
    }
}
```

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `cancel` в выражении `slow.cancel(true)` и нажми `Ctrl+Alt+B`, затем выбери класс `FutureTask`.

Пример запускает задачу на десять секунд и через сто миллисекунд отменяет её.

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

Иногда нужно остановить все задачи сразу. Для этого у интерфейса `ExecutorService` есть метод `shutdownNow()`. Javadoc описывает его так: «There are no guarantees beyond best-effort attempts to stop processing actively executing tasks. For example, typical implementations will cancel via Thread.interrupt, so any task that fails to respond to interrupts may never terminate».

В классе `ThreadPerTaskExecutor` метод `shutdownNow()` делает **interrupt** всем потокам **executor**. Это видно в закрытом методе `tryShutdownAndTerminate`, который вызывает `threads.forEach(Thread::interrupt)`.

Пример запускает задачу и останавливает её через `shutdownNow()`.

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

Итак, мы остановили задачи двумя способами. Метод `cancel(true)` интерфейса `Future` делает **interrupt** одной задаче. Метод `shutdownNow()` интерфейса `ExecutorService` делает **interrupt** всем выполняющимся задачам **executor**.

![future.cancel(true) ставит флаг interrupt у virtual thread задачи, sleep бросает InterruptedException, задача останавливается](images/lesson07-cancel-interrupt.png)

*`future.cancel(true)` ставит флаг **interrupt** у **virtual thread** задачи. `Thread.sleep` просыпается с `InterruptedException`, и задача останавливается.*

<a id="lesson07-oshibka-vyzova"></a>
### Ошибка вызова

Вызов может завершиться исключением. Тогда метод `get()` интерфейса `Future` бросает `ExecutionException`. Javadoc описывает это так: «ExecutionException if the computation threw an exception».

- Исключение задачи не теряется. Оно лежит внутри `ExecutionException` как причина.
- Настоящую причину возвращает метод `getCause()`.
- В классе `FutureTask` это делает закрытый метод `report`, который выполняет `throw new ExecutionException((Throwable)x)`.

Пример запускает вызов, который бросает `IllegalStateException`, и разбирает исключение из `get()`.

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

Итак, ошибка вызова пришла из метода `get()` интерфейса `Future` как `ExecutionException`. Настоящую причину мы получили методом `getCause()`.

<a id="lesson07-obshchiy-timeout-schitayut-vruchnuyu"></a>
### Общий **timeout** считают вручную

У `Future` нет общего **timeout** на группу задач. **timeout** задаётся отдельно на каждый вызов `get`. Поэтому общий **timeout** считают вручную.

- Сначала один раз вычисляют момент **deadline**.
- Перед каждым `get` вычисляют остаток времени до **deadline**.
- Остаток может стать нулём или отрицательным.
- Для уже готового результата это не мешает, и `get` вернёт его сразу.

Почему `get` с нулевым остатком возвращает готовый результат, видно в классе `FutureTask`:

```java
int s = state;
if (s <= COMPLETING &&
    (s = awaitDone(true, unit.toNanos(timeout))) <= COMPLETING)
    throw new TimeoutException();
return report(s);
```

- Если задача уже завершилась, условие `s <= COMPLETING` ложно.
- Тогда метод не ждёт и сразу возвращает результат через `report(s)`.

Пример ждёт сто миллисекунд, пока быстрая задача завершится, и вызывает `get` с нулевым **timeout**.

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

Итак, мы вызвали `get(0, TimeUnit.MILLISECONDS)` у готового `Future` и получили результат. Значит, остаток времени до **deadline** можно передавать в `get`, даже если он стал нулём.

Задание этого урока собирает всё вместе.

- Нужно запустить вызовы.
- Нужно считать общий остаток времени.
- При **timeout** нужно сделать **interrupt** всем незавершённым вызовам.
- Нужно честно сообщить об ошибке вызова.

Так сделан класс `FutureReportService` в проекте.

- В режиме `wait` **executor** закрывается через `close()` и ждёт все задачи, даже ненужные.
- В режиме `leak` задачи переживают запрос.
- Тесты `futuresWaitForUselessSubtasks` и `futuresLeakWorkAfterResponse` в `ReportScenariosTest` показывают оба поведения.

[↑ К оглавлению](#toc)

<a id="lesson07-vyvody"></a>
## Выводы

- Несколько вызовов в **virtual threads** через `Future` занимают время самого медленного вызова, а не сумму.
- `get` с **timeout** бросает `TimeoutException`, но не останавливает задачу. Это **work leak**.
- Чтобы остановить задачу, нужен `cancel(true)` или `shutdownNow()`. Оба метода делают **interrupt**.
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

Примеры этого урока лежат в классе `Lesson07ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson07/examples/Lesson07ExamplesTest.java`.

Тесты идут в том же порядке, что и разделы теории. Это `submitReturnsFutureAndGetWaitsForResult`, `parallelCallsTakeAsLongAsTheSlowestOne`, `getWithTimeoutThrowsButTaskKeepsRunning`, `cancelWithInterruptStopsTask`, `shutdownNowInterruptsEveryRunningTask`, `failureOfCallIsWrappedIntoExecutionException` и `getOfCompletedFutureIgnoresZeroTimeout`.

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

Урок 7 показал, как это сделать на `ExecutorService` и `Future`.

- Общего **timeout** у `Future` нет, поэтому его считают вручную по остатку до **deadline**.
- Вызов, который опоздал, продолжает работать, пока ему не сделают **interrupt**. Это **work leak**.

В задании вы пишете класс `TimedAggregator`. Класс принимает вызовы и общий **timeout**. Вызовы здесь представлены типом `Callable<String>`. Каждый вызов возвращает строку.

<a id="lesson07-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать один класс `TimedAggregator`. Он лежит в файле `src/main/java/ru/interview/loom/lessons/lesson07/TimedAggregator.java`. Пакет класса `ru.interview.loom.lessons.lesson07`.

Метод `public List<String> collectAll(List<Callable<String>> calls, Duration timeout) throws InterruptedException, ExecutionException, TimeoutException` должен делать следующее.

- Метод запускает все вызовы одновременно в **virtual threads**.
- Метод возвращает результаты в порядке вызовов.
- **timeout** общий на все вызовы, а не на каждый вызов отдельно.
- Если время вышло, метод бросает `TimeoutException`.
- Перед выходом из метода все незавершённые вызовы получают **interrupt**.
- Если вызов завершился ошибкой, метод бросает `ExecutionException`.
- Для пустого списка метод возвращает пустой список.

Другие классы и тесты менять не нужно.

<a id="lesson07-zadanie-kak-proverit"></a>
### Как проверить

Тест называется `Lesson07ExerciseTest`. Он лежит в файле `src/test/java/ru/interview/loom/lessons/lesson07/Lesson07ExerciseTest.java`.

Тест использует двух помощников из папки `src/test/java/ru/interview/loom/lessons/`. Писать их не нужно.

- Помощник `CallProbe` делает вызовы, которые спят заданное время, а потом возвращают строку или бросают ошибку.
- Помощник `InterruptionWatch` запоминает, что спящий вызов получил **interrupt**.

Тест состоит из пяти проверок.

- Три вызова спят по триста миллисекунд, а **timeout** равен трём секундам. Результаты должны прийти в порядке `курс`, `котировка`, `новости`. Метод должен вернуться быстрее чем за семьсот миллисекунд. Это значит, что вызовы шли одновременно.
- Один вызов спит пятьдесят миллисекунд, другой вызов спит десять секунд, а **timeout** равен пятистам миллисекундам. Метод должен бросить `TimeoutException` и вернуться быстрее чем за три секунды. Медленный вызов должен получить **interrupt** в течение двух секунд.
- Один вызов спит пятьсот миллисекунд, другой вызов спит одну секунду, а **timeout** равен семистам миллисекундам. Метод должен бросить `TimeoutException`. Так тест ловит решение, в котором каждый вызов ждёт свой полный **timeout**.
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

- Вычислите момент **deadline** один раз перед ожиданием.
- Перед каждым `get` вычисляйте остаток до **deadline**.
- Передавайте остаток в `get` как **timeout**.
- Сделайте **interrupt** всем вызовам через `cancel(true)` в блоке `finally`.

Закрывайте **executor** после `cancel(true)`. Иначе `close` будет ждать медленные вызовы.

[↑ К оглавлению](#toc)
