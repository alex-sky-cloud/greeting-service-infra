# Урок 3. Много **blocking** задач и почему **thread pool** не нужен

После урока вы сможете запустить десятки тысяч **blocking** задач и объяснить, почему **thread pool** для них не нужен.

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

<a id="lesson03-teoriya"></a>
## Теория

<a id="lesson03-chto-takoe-blocking-zadacha"></a>
### Что такое **blocking** задача

**blocking** задача большую часть времени ждёт. Она ждёт ответ сервера, строку из базы или элемент очереди. Пока задача ждёт, её поток ничего не делает.

<a id="lesson03-pochemu-thread-pool-nuzhen-dlya-platform-threads"></a>
### Почему **thread pool** нужен для **platform threads**

С **platform threads** такое ожидание дорого.

- **OS threads** мало, поэтому их берегут и собирают в **thread pool**.
- Размер **thread pool** ограничивает число задач, которые ждут одновременно.

<a id="lesson03-pochemu-thread-pool-ne-nuzhen-dlya-virtual-threads"></a>
### Почему **thread pool** не нужен для **virtual threads**

С **virtual threads** всё иначе.

- Ожидающий **virtual thread** освобождает **carrier thread** и почти ничего не стоит.
- Поэтому на каждую задачу берут свой собственный **virtual thread**.

Правило звучит так.

- Каждая задача получает свой поток.
- **virtual threads** не помещают в **thread pool**.

<a id="lesson03-desyat-tysyach-zadach-so-snom"></a>
### Десять тысяч задач со сном

Проверим это на цифрах. Десять тысяч задач спят по одной секунде каждая.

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

Все задачи укладываются примерно в секунду. **thread pool** из двухсот **platform threads** прошёл бы их за пятьдесят секунд. В тесте стоит запас до восьми секунд на случай медленной машины.

![Десять тысяч virtual threads спят одновременно около одной секунды, carrier threads свободны](images/lesson03-ten-thousand-sleep.png)

*Десять тысяч спящих задач укладываются примерно в одну секунду.*

<a id="lesson03-sravnenie-s-fixed-thread-pool"></a>
### Сравнение с **fixed thread pool**

Сравним с **fixed thread pool**. **thread pool** из десяти потоков проходит сто задач десятью волнами по сто миллисекунд. Это тысяча миллисекунд. **virtual threads** справляются быстрее.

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

<a id="lesson03-kazhdaya-zadacha-poluchaet-svoy-potok"></a>
### Каждая задача получает свой поток

Каждая задача действительно получает отдельный поток. Тысяча задач даёт тысячу разных идентификаторов.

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

<a id="lesson03-deshevyy-blocking"></a>
### Дешёвый **blocking**

**blocking** для **virtual thread** можно вызвать любым стандартным способом. Это `sleep`, `join`, сетевой ввод и вывод, а также ожидание в очереди. Для **virtual thread** все они дёшевы, потому что выполняют **unmount**.

Есть исключение. Многие операции с файлами не выполняют **unmount** и держат **carrier thread**. Тогда JDK временно увеличивает число **carrier threads**. Это описывает JEP 444.

Например, тысяча потребителей ждёт элемент в `take()`. Потом производитель кладёт в очередь тысячу чисел. Все потребители получают по одному числу.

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

Вывод:

```text
сумма полученных чисел: 500500
```

Сумма всех чисел от одного до тысячи равна пятистам тысячам пятистам.

![Тысяча virtual threads ждёт в take, ни один не занимает OS thread](images/lesson03-waiting-in-queue.png)

*Ожидание в очереди не занимает **OS thread**.*

<a id="lesson03-granitsa-dlya-vychisleniy-na-protsessore"></a>
### Граница для вычислений на процессоре

Есть граница, о которой нужно помнить. **virtual threads** не ускоряют вычисления на процессоре. Если задача считает, а не ждёт, число **carrier threads** остаётся ограниченным, и выигрыша нет. Для таких задач нужен обычный **thread pool** по числу ядер.

В проекте loom-aggregator это уже работает. Настройка `spring.threads.virtual.enabled` в `application.yaml` включает **virtual thread** на каждый запрос Tomcat. **thread pool** обработчиков запросов в приложении нет.

[↑ К оглавлению](#toc)

<a id="lesson03-vyvody"></a>
## Выводы

- **blocking** задача большую часть времени ждёт, и её поток в этот момент ничего не делает.
- Для **platform threads** ожидание дорого, поэтому их собирают в **thread pool**.
- **virtual thread** при ожидании освобождает **carrier thread**, поэтому каждую задачу запускают в своём потоке и не кладут **virtual threads** в **thread pool**.
- Десять тысяч задач со сном по секунде укладываются примерно в одну секунду.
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

Примеры лежат в классе `Lesson03ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson03/examples/Lesson03ExamplesTest.java`.

Тесты идут в порядке теории. Это `tenThousandSleepingTasksFinishInAboutOneSecond`, `fixedPoolMakesBlockingTasksWaitInTurn`, `everyTaskGetsItsOwnThread` и `thousandConsumersWaitOnQueueWithoutPool`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson03.examples.Lesson03ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Тест с десятью тысячами задач идёт около секунды.

[↑ К оглавлению](#toc)

<a id="lesson03-zadanie"></a>
## Задание

Нужно написать класс `BlockingTasks`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson03/BlockingTasks.java`.

Метод `runAll` запускает заданное число задач. Каждая задача спит заданное время. Метод возвращает число задач, которые завершились.

Метод `sumOfIndexes` запускает задачи с номерами от нуля. Задача с номером `i` спит заданное время и возвращает `i`. Метод возвращает сумму всех номеров.

Метод `countDistinctThreads` запускает задачи, и каждая запоминает идентификатор своего потока перед сном. Метод возвращает число разных потоков.

Используйте `Executors.newVirtualThreadPerTaskExecutor()` и `try` с ресурсами. **fixed thread pool** не подходит, потому что тест на десять тысяч задач не уложится в срок.

Тест задания называется `Lesson03ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson03/Lesson03ExerciseTest.java`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson03.Lesson03ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson03ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все четыре теста зелёные. Тест на десять тысяч задач должен пройти меньше чем за восемь секунд.

[↑ К оглавлению](#toc)
