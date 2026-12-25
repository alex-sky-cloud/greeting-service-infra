# Урок 3. Много **blocking** задач и почему **thread pool** не нужен

После урока вы сможете запустить десятки тысяч **blocking** задач. Вы также сможете объяснить, почему для таких задач на **virtual threads** **thread pool** не нужен.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson03-teoriya)
  - [Что такое blocking задача](#lesson03-chto-takoe-blocking-zadacha)
  - [Почему thread pool нужен для platform threads](#lesson03-pochemu-thread-pool-nuzhen-dlya-platform-threads)
  - [Почему thread pool не нужен для virtual threads](#lesson03-pochemu-thread-pool-ne-nuzhen-dlya-virtual-threads)
  - [Десять тысяч задач со сном](#lesson03-desyat-tysyach-zadach-so-snom)
  - [Сравнение с fixed thread pool](#lesson03-sravnenie-s-fixed-thread-pool)
  - [Каждая задача получает свой поток](#lesson03-kazhdaya-zadacha-poluchaet-svoy-potok)
  - [Дешёвый blocking](#lesson03-deshevyy-blocking)
  - [Граница для вычислений на процессоре](#lesson03-granitsa-dlya-vychisleniy-na-protsessore)
- [Выводы](#lesson03-vyvody)
- [Ссылки](#lesson03-ssylki)
- [Пример в тестах](#lesson03-primer-v-testakh)
- [Задание](#lesson03-zadanie)
  - [Ситуация](#lesson03-zadanie-situatsiya)
  - [Что нужно написать](#lesson03-zadanie-chto-napisat)
  - [Как проверить](#lesson03-zadanie-kak-proverit)
  - [Подсказка](#lesson03-zadanie-podskazka)

<a id="lesson03-teoriya"></a>
## Теория

<a id="lesson03-chto-takoe-blocking-zadacha"></a>
### Что такое **blocking** задача

**blocking** задача это задача, которая большую часть времени ждёт, а не считает.

- Она ждёт ответ сервера.
- Она ждёт строку из базы данных.
- Она ждёт элемент из очереди.

Пока задача ждёт, её поток не выполняет полезной работы. Вопрос в том, сколько стоит такое ожидание для разных видов потоков.

<a id="lesson03-pochemu-thread-pool-nuzhen-dlya-platform-threads"></a>
### Почему **thread pool** нужен для **platform threads**

Для **platform threads** ожидание стоит дорого.

- Каждый **platform thread** занимает один **OS thread** на всё время своей жизни. Ожидающий **platform thread** тоже держит свой **OS thread**.
- **OS threads** дорогие, и их можно создать немного. Поэтому их берегут и используют повторно в **thread pool**.
- Размер **thread pool** ограничивает число задач, которые могут ждать одновременно.

<a id="lesson03-pochemu-thread-pool-ne-nuzhen-dlya-virtual-threads"></a>
### Почему **thread pool** не нужен для **virtual threads**

Для **virtual threads** ожидание стоит дёшево.

- Когда **virtual thread** входит в **blocking**, он выполняет **unmount** и освобождает **carrier thread**.
- Сам **virtual thread** в это время хранится как объект в **heap** и почти ничего не стоит.
- Поэтому на каждую задачу создают свой собственный **virtual thread**, а повторно потоки не используют.

Из этого следует правило.

- Каждая задача получает свой поток.
- **virtual threads** не помещают в **thread pool**.

<a id="lesson03-desyat-tysyach-zadach-so-snom"></a>
### Десять тысяч задач со сном

Проверим правило на цифрах. Задачу ожидания здесь изображает метод `Thread.sleep(Duration duration)`.

- Метод объявлен в классе `java.lang.Thread` и появился в Java 19.
- Javadoc описывает его так: «Causes the currently executing thread to sleep (temporarily cease execution) for the specified duration, subject to the precision and accuracy of system timers and schedulers».

Внутри `Thread.sleep` вызывает закрытый метод `sleepNanos`. Этот метод проверяет, какой поток сейчас работает:

```java
if (currentThread() instanceof VirtualThread vthread) {
    vthread.sleepNanos(nanos);
} else {
    sleepNanos0(nanos);
}
```

- Для **platform thread** вызывается нативный метод `sleepNanos0`, и **OS thread** спит вместе с потоком.
- Для **virtual thread** вызывается метод `sleepNanos` класса `java.lang.VirtualThread`. Он вызывает `parkNanos`, и **virtual thread** выполняет **unmount**.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `sleep` в выражении `Thread.sleep(...)` и нажми `Ctrl+B`. IDEA откроет класс `Thread`. Метод `VirtualThread.sleepNanos` лежит в файле `VirtualThread.java` того же пакета `java.lang`.

Пример запускает десять тысяч задач через `Executors.newVirtualThreadPerTaskExecutor()`. Каждая задача спит одну секунду.

```java
public static void main(String[] args) {
    AtomicInteger finished = new AtomicInteger();
    long startedAt = System.nanoTime();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int index = 0; index < 10_000; index++) {
            executor.submit(() -> {
                Thread.sleep(Duration.ofSeconds(1));
                finished.incrementAndGet();
                return null;
            });
        }
    }
    Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

    System.out.println("завершено задач: " + finished.get());
    System.out.println("время, мс: " + elapsed.toMillis());
}
```

Вывод:

```text
завершено задач: 10000
время, мс: 1078
```

Время зависит от машины.

Все задачи укладываются примерно в одну секунду, потому что все десять тысяч потоков спят одновременно. **thread pool** из двухсот **platform threads** прошёл бы эти задачи за пятьдесят секунд. В тесте стоит запас до восьми секунд на случай медленной машины.

![Десять тысяч virtual threads спят одновременно около одной секунды, carrier threads свободны](images/lesson03-ten-thousand-sleep.png)

*Десять тысяч спящих задач укладываются примерно в одну секунду.*

Итак, мы запустили десять тысяч **blocking** задач через `Executors.newVirtualThreadPerTaskExecutor()`. Метод `Thread.sleep` из класса `java.lang.Thread` передал ожидание в `VirtualThread.sleepNanos`, и каждый поток выполнил **unmount**.

<a id="lesson03-sravnenie-s-fixed-thread-pool"></a>
### Сравнение с **fixed thread pool**

Теперь сравним **virtual threads** с **fixed thread pool**. **fixed thread pool** это **thread pool** с постоянным числом **platform threads**.

**fixed thread pool** создаёт статический метод `Executors.newFixedThreadPool(int nThreads)`. Метод объявлен в классе `java.util.concurrent.Executors`. Javadoc описывает его так: «Creates a thread pool that reuses a fixed number of threads operating off a shared unbounded queue. At any point, at most nThreads threads will be active processing tasks. If additional tasks are submitted when all threads are active, they will wait in the queue until a thread is available».

- Метод возвращает объект класса `ThreadPoolExecutor`.
- Если все потоки заняты, новые задачи ждут в очереди.

Пример запускает сто задач по сто миллисекунд двумя способами. **thread pool** из десяти потоков проходит сто задач десятью волнами по сто миллисекунд. Это тысяча миллисекунд. **virtual threads** выполняют все задачи сразу.

```java
public static void main(String[] args) {
    Duration pause = Duration.ofMillis(100);
    Duration poolTime = measure(Executors.newFixedThreadPool(10), 100, pause);
    Duration virtualTime = measure(Executors.newVirtualThreadPerTaskExecutor(), 100, pause);

    System.out.println("fixed thread pool, мс: " + poolTime.toMillis());
    System.out.println("virtual threads, мс:   " + virtualTime.toMillis());
}

static Duration measure(ExecutorService executor, int taskCount, Duration pause) {
    long startedAt = System.nanoTime();
    try (executor) {
        for (int index = 0; index < taskCount; index++) {
            executor.submit(() -> {
                Thread.sleep(pause);
                return null;
            });
        }
    }
    return Duration.ofNanos(System.nanoTime() - startedAt);
}
```

Вывод:

```text
fixed thread pool, мс: 1008
virtual threads, мс:   110
```

Время зависит от машины.

![fixed thread pool из десяти platform threads идёт волнами, virtual threads справляются сразу](images/lesson03-pool-vs-virtual.png)

*Такой **fixed thread pool** идёт волнами, **virtual threads** работают сразу.*

Итак, мы сравнили `Executors.newFixedThreadPool(10)` и `Executors.newVirtualThreadPerTaskExecutor()` из класса `java.util.concurrent.Executors`. В **fixed thread pool** задачи ждут свободный поток в очереди, а **virtual threads** ждут все вместе.

<a id="lesson03-kazhdaya-zadacha-poluchaet-svoy-potok"></a>
### Каждая задача получает свой поток

Теперь проверим, что каждая задача действительно получает отдельный поток. Для этого задача запоминает идентификатор своего потока.

Идентификатор возвращает метод `threadId()`. Метод объявлен в классе `java.lang.Thread` и появился в Java 19. Javadoc описывает его так: «Returns the identifier of this Thread. The thread ID is a positive long number generated when this thread was created. The thread ID is unique and remains unchanged during its lifetime».

Пример запускает тысячу задач. Идентификаторы потоков собираются в потокобезопасное множество из `ConcurrentHashMap.newKeySet()`.

```java
public static void main(String[] args) {
    Set<Long> threadIds = ConcurrentHashMap.newKeySet();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int index = 0; index < 1_000; index++) {
            executor.submit(() -> {
                threadIds.add(Thread.currentThread().threadId());
                Thread.sleep(Duration.ofMillis(50));
                return null;
            });
        }
    }

    System.out.println("разных потоков на 1000 задач: " + threadIds.size());
}
```

Вывод:

```text
разных потоков на 1000 задач: 1000
```

Итак, мы получили тысячу разных идентификаторов через метод `threadId()` класса `java.lang.Thread`. Значит, `Executors.newVirtualThreadPerTaskExecutor()` создал новый поток на каждую задачу.

<a id="lesson03-deshevyy-blocking"></a>
### Дешёвый **blocking**

Для **virtual thread** дёшев не только `sleep`. Любой стандартный способ ожидания тоже выполняет **unmount**.

- Это `Thread.sleep`.
- Это `Thread.join`.
- Это сетевой ввод и вывод.
- Это ожидание в очереди.

Рассмотрим механизм на примере пакета `java.util.concurrent`. Ожидание в его классах в итоге вызывает `LockSupport.park()` из пакета `java.util.concurrent.locks`. Для **virtual thread** этот метод передаёт управление в `VirtualThread.park()`, и поток выполняет **unmount**.

У этого правила есть исключение. Операции с файлами не выполняют **unmount**. Пока **virtual thread** читает файл или пишет в него, он держит **carrier thread**.

JEP 444 говорит, что в этом случае JDK временно увеличивает число **carrier threads**. Это называется компенсацией. В JDK 27 компенсация остаётся только для операций с файлами, которые могут блокироваться надолго.

- Компенсацию включает метод `Blocker.begin()` из класса `jdk.internal.misc.Blocker`. Метод вызывает `CarrierThread.beginBlocking()`, и **scheduler** может добавить один **carrier thread** на время операции.
- У метода есть вариант `Blocker.begin(boolean blocking)`. Если аргумент равен `false`, компенсации нет.
- Класс `sun.nio.ch.FileChannelImpl` вызывает при чтении `Blocker.begin(direct)`. Флаг `direct` означает чтение в обход кэша ОС. При обычном чтении флаг равен `false`, поэтому компенсации нет.
- При записи `FileChannelImpl` вызывает `Blocker.begin(sync || direct)`. Компенсация есть только при синхронной записи или записи в обход кэша.
- Методы `FileChannel.force` и `FileChannel.lock` вызывают `Blocker.begin()` без условий. Они всегда включают компенсацию.
- Метод `FileInputStream.read()` вызывает native метод `read0()` и `Blocker` не использует.

Обычное чтение файла обычно берёт данные из кэша ОС и заканчивается быстро. Поэтому JDK 27 не добавляет **carrier thread** на каждое такое чтение. Пока чтение идёт, **carrier thread** всё равно занят.

Посмотреть код можно в IntelliJ IDEA. Нажми `Ctrl+N`, включи поиск по классам JDK и введи `FileChannelImpl`. В методе `read(ByteBuffer)` найди строку `Blocker.begin(direct)`.

Рассмотрим ожидание в очереди. Очередь здесь это объект класса `java.util.concurrent.LinkedBlockingQueue`. Метод `take()` этого класса забирает элемент из очереди. Если очередь пуста, метод ждёт.

- Внутри `take()` ждёт на условии `notEmpty.await()`. Это условие связано с `ReentrantLock`.
- Метод `await()` в итоге вызывает `LockSupport.park()`.
- Поэтому ожидающий **virtual thread** выполняет **unmount** и не занимает **OS thread**.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `take` в выражении `queue::take` и нажми `Ctrl+Alt+B`, затем выбери класс `LinkedBlockingQueue`.

Пример запускает тысячу потребителей, и каждый ждёт элемент в `take()`. Потом производитель кладёт в очередь тысячу чисел. Каждый потребитель получает одно число.

```java
public static void main(String[] args) throws Exception {
    BlockingQueue<Integer> queue = new LinkedBlockingQueue<>();
    List<Future<Integer>> consumers = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
        for (int index = 0; index < 1_000; index++) {
            consumers.add(executor.submit(queue::take));
        }
        // Тысяча потоков уже ждёт в take(). Теперь кладём в очередь числа.
        for (int number = 1; number <= 1_000; number++) {
            queue.put(number);
        }

        long sum = 0;
        for (Future<Integer> consumer : consumers) {
            sum += consumer.get();
        }
        System.out.println("сумма полученных чисел: " + sum);
    }
}
```

Программа складывает числа, которые получили потребители. 
- Это сумма **арифметической прогрессии**: 1 + 2 + … + 1000.

Цикл `put` кладёт в очередь подряд числа от 1 до 1000.

- Первая итерация: переменная `number` равна 1, метод `put` кладёт в очередь число 1.
- Вторая итерация: переменная `number` равна 2, метод `put` кладёт в очередь число 2.
- Так до тысячи: последнее положенное число — 1000.

Цикл `consumer.get()` забирает эти числа по одному и прибавляет к переменной `sum`.

- Перед циклом `sum` равна 0.
- Первая итерация: `get()` возвращает одно число из очереди, программа прибавляет его к `sum`.
- Вторая итерация: `get()` возвращает следующее число, программа снова прибавляет его к `sum`.
- Так до тысячи потребителей. Порядок чисел в сумме не важен: в ней участвуют все числа от 1 до 1000.

Сумму первых `n` натуральных чисел считают по формуле **арифметической прогрессии**:

```text

n = 1000                    // сколько чисел положили в очередь: от 1 до 1000
сумма = n * (n + 1) / 2     // сумма арифметической прогрессии 1 + 2 + ... + n
сумма = 1000 * 1001 / 2     // 500500
```

Поэтому консоль печатает `500500`. Если бы какой-то потребитель не получил число или получил одно и то же дважды, сумма была бы другой.

Вывод:

```text
сумма полученных чисел: 500500
```

Каждый потребитель получил своё число. Сумма совпала с формулой.

![Тысяча virtual threads ждёт в take, ни один не занимает OS thread](images/lesson03-waiting-in-queue.png)

*Ожидание в очереди не занимает **OS thread**.*

Итак, мы заставили тысячу **virtual threads** ждать в методе `take()` класса `java.util.concurrent.LinkedBlockingQueue`. Ожидание дошло до `LockSupport.park()`, и потоки выполнили **unmount**.

<a id="lesson03-granitsa-dlya-vychisleniy-na-protsessore"></a>
### Граница для вычислений на процессоре

У этого правила есть граница. **virtual threads** не ускоряют вычисления на процессоре.

- Задача, которая считает, не входит в **blocking** и не выполняет **unmount**.
- Число **carrier threads** ограничено числом ядер, поэтому выигрыша нет.
- Для таких задач нужен обычный **thread pool** по числу ядер.

В проекте loom-aggregator это правило уже работает. Настройка `spring.threads.virtual.enabled` в файле `application.yaml` включает **virtual thread** на каждый запрос Tomcat. Поэтому **thread pool** обработчиков запросов в приложении нет.

[↑ К оглавлению](#toc)

<a id="lesson03-vyvody"></a>
## Выводы

- **blocking** задача большую часть времени ждёт, и её поток в это время не выполняет полезной работы.
- Для **platform threads** ожидание дорого, поэтому их собирают в **thread pool**.
- **virtual thread** при ожидании освобождает **carrier thread**. Поэтому каждую задачу запускают в своём потоке и не кладут **virtual threads** в **thread pool**.
- Десять тысяч задач со сном по одной секунде укладываются примерно в одну секунду.
- **virtual threads** не ускоряют вычисления на процессоре. Для таких задач нужен **thread pool** по числу ядер.

[↑ К оглавлению](#toc)

<a id="lesson03-ssylki"></a>
## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle, раздел о том, что virtual threads не помещают в thread pool](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса Executors](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Executors.html)

[↑ К оглавлению](#toc)

<a id="lesson03-primer-v-testakh"></a>
## Пример в тестах

Примеры этого урока лежат в классе `Lesson03ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson03/examples/Lesson03ExamplesTest.java`.

Тесты идут в том же порядке, что и разделы теории. Это `tenThousandSleepingTasksFinishInAboutOneSecond`, `fixedPoolMakesBlockingTasksWaitInTurn`, `everyTaskGetsItsOwnThread` и `thousandConsumersWaitOnQueueWithoutPool`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson03.examples.Lesson03ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Тест с десятью тысячами задач идёт около одной секунды.

[↑ К оглавлению](#toc)

<a id="lesson03-zadanie"></a>
## Задание

<a id="lesson03-zadanie-situatsiya"></a>
### Ситуация

Урок 3 показал, что для **blocking** задач на **virtual threads** **thread pool** не нужен. Каждая задача получает свой **virtual thread**. Тысячи спящих задач не мешают друг другу.

В задании каждая задача только спит заданное время. Сон заменяет ожидание ответа от внешнего сервиса.

Вы пишете три класса. Каждый класс запускает много таких задач, но возвращает свой результат.

- Первый класс считает завершённые задачи.
- Второй класс складывает номера задач.
- Третий класс считает, сколько разных потоков выполнили задачи.

<a id="lesson03-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать три класса. Все три класса лежат в папке `src/main/java/ru/interview/loom/lessons/lesson03/`. Пакет у всех классов `ru.interview.loom.lessons.lesson03`.

- Класс `BlockingTasks`. Метод `public int runAll(int taskCount, Duration pause) throws InterruptedException` запускает `taskCount` задач. Каждая задача спит `pause` и завершается. Метод возвращает число задач, которые завершились.
- Класс `IndexedBlockingTasks`. Метод `public long sumOfIndexes(int taskCount, Duration pause) throws InterruptedException, ExecutionException` запускает `taskCount` задач с номерами от нуля.
  - Задача с номером `i` спит `pause` и возвращает `i`.
  - Метод возвращает сумму всех номеров.
  - Результат задачи приходит через `Future.get()`, поэтому метод объявляет `ExecutionException`.
- Класс `DistinctThreadCounter`. Метод `public int countDistinctThreads(int taskCount, Duration pause) throws InterruptedException` запускает `taskCount` задач. Каждая задача запоминает идентификатор своего потока и спит `pause`. Метод возвращает число разных потоков.

Правила для всех трёх методов.

- Запускайте задачи через `Executors.newVirtualThreadPerTaskExecutor()` в блоке `try` с ресурсами.
- **fixed thread pool** не подходит. Десять тысяч задач по одной секунде в нём не уложатся в восемь секунд.
- Другие классы и тесты менять не нужно.

<a id="lesson03-zadanie-kak-proverit"></a>
### Как проверить

Для каждого класса есть свой тест. Все тесты лежат в папке `src/test/java/ru/interview/loom/lessons/lesson03/`.

- `Lesson03ExerciseTest` проверяет `BlockingTasks`.
  - В первом тесте метод запускает десять тысяч задач по одной секунде. Метод должен вернуть `10000` и уложиться меньше чем в восемь секунд.
  - Во втором тесте метод запускает ноль задач и должен вернуть `0`.
- `Lesson03IndexedExerciseTest` проверяет `IndexedBlockingTasks`. Метод запускает сто задач с номерами от `0` до `99`. Он должен вернуть `4950`.
- `Lesson03DistinctThreadsExerciseTest` проверяет `DistinctThreadCounter`. Метод запускает тысячу задач. Он должен вернуть `1000`, потому что каждая задача выполняется в своём потоке.

Пока заготовки не написаны, тесты падают. Это нормально.

Запуск всех тестов задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson03.*ExerciseTest"
```

Запуск одного теста задания.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson03.Lesson03ExerciseTest"
```

В IntelliJ IDEA откройте нужный класс теста и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все четыре теста зелёные.

<a id="lesson03-zadanie-podskazka"></a>
### Подсказка

Задачи выполняются в разных потоках одновременно. Поэтому для счёта и для набора идентификаторов нужны потокобезопасные средства.

- Для счёта подойдёт атомарный счётчик, например `AtomicInteger`.
- Для идентификаторов подойдёт потокобезопасное множество, например `ConcurrentHashMap.newKeySet()`.
- Обычный `ArrayList` или `HashSet` не подходит.

Идентификатор потока возвращает метод `threadId()` класса `Thread`. Как каждая задача получает свой поток, показывает раздел «Каждая задача получает свой поток».

[↑ К оглавлению](#toc)
