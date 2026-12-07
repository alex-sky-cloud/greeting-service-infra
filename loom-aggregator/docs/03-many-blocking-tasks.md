# Урок 3. Много блокирующих задач и почему пул не нужен

После урока вы сможете запустить десятки тысяч блокирующих задач и объяснить, почему пул потоков для них не нужен.

## Теория

Блокирующая задача большую часть времени ждёт. Она ждёт ответ сервера, строку из базы или элемент очереди. Пока задача ждёт, её поток ничего не делает.

С платформенными потоками такое ожидание дорого. Потоков ОС мало, поэтому их берегут и собирают в пул. Размер пула ограничивает число задач, которые ждут одновременно.

С виртуальными потоками всё иначе. Ожидающий виртуальный поток отпускает носитель и почти ничего не стоит. Поэтому на каждую задачу берут свой собственный виртуальный поток. Это правило звучит так. Каждая задача получает свой поток, виртуальные потоки не пулят.

Проверим это на цифрах. Десять тысяч задач спят по одной секунде каждая.

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int index = 0; index < 10_000; index++) {
        executor.submit(() -> {
            Thread.sleep(Duration.ofSeconds(1));
            finished.incrementAndGet();
            return null;
        });
    }
}
```

Все задачи укладываются примерно в секунду. Пул из двухсот платформенных потоков прошёл бы их за пятьдесят секунд. В тесте стоит запас до восьми секунд на случай медленной машины.

```java
assertThat(finished.get()).isEqualTo(10_000);
assertThat(elapsed).isLessThan(Duration.ofSeconds(8));
```

![Десять тысяч виртуальных потоков спят одновременно около одной секунды, носители свободны](images/lesson03-ten-thousand-sleep.png)

*Десять тысяч спящих задач укладываются примерно в одну секунду.*


Сравним с пулом фиксированного размера. Пул из десяти потоков проходит сто задач десятью волнами по сто миллисекунд. Это тысяча миллисекунд. Виртуальные потоки справляются быстрее.

```java
Duration poolTime = measure(Executors.newFixedThreadPool(10), 100, pause);
Duration virtualTime = measure(Executors.newVirtualThreadPerTaskExecutor(), 100, pause);

assertThat(poolTime).isGreaterThanOrEqualTo(Duration.ofMillis(1_000));
assertThat(virtualTime).isLessThan(poolTime);
```

![Пул из десяти платформенных потоков идёт волнами, виртуальные потоки справляются сразу](images/lesson03-pool-vs-virtual.png)

*Пул фиксированного размера идёт волнами, виртуальные потоки работают сразу.*


Каждая задача действительно получает отдельный поток. Тысяча задач даёт тысячу разных идентификаторов.

```java
executor.submit(() -> {
    threadIds.add(Thread.currentThread().threadId());
    Thread.sleep(Duration.ofMillis(50));
    return null;
});
...
assertThat(threadIds).hasSize(1_000);
```

Блокировать виртуальный поток можно любым стандартным способом. Это `sleep`, `join`, ввод и вывод, а также ожидание в очереди. Для виртуального потока все они дёшевы.

Например, тысяча потребителей ждёт элемент в `take()`. Потом производитель кладёт в очередь тысячу чисел. Все потребители получают по одному числу.

```java
for (int index = 0; index < 1_000; index++) {
    consumers.add(executor.submit(queue::take));
}
// Тысяча потоков уже ждёт в take(). Теперь кладём в очередь числа.
for (int number = 1; number <= 1_000; number++) {
    queue.put(number);
}
```

Сумма всех чисел от одного до тысячи равна пятистам тысячам пятистам.

```java
assertThat(sum).isEqualTo(500_500);
```

![Тысяча виртуальных потоков ждёт в take, ни один не занимает поток ОС](images/lesson03-waiting-in-queue.png)

*Ожидание в очереди не занимает поток операционной системы.*


Есть граница, о которой нужно помнить. Виртуальные потоки не ускоряют вычисления на процессоре. Если задача считает, а не ждёт, число носителей остаётся ограниченным, и выигрыша нет. Для таких задач нужен обычный пул по числу ядер.

В проекте loom-aggregator это уже работает. Настройка `spring.threads.virtual.enabled` в `application.yaml` включает виртуальный поток на каждый запрос Tomcat. Пула обработчиков запросов в приложении нет.

## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle, раздел о том, что виртуальные потоки не пулят](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса Executors](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/Executors.html)

## Пример в тестах

Примеры лежат в классе `Lesson03ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson03/examples/Lesson03ExamplesTest.java`.

Тесты идут в порядке теории. Это `tenThousandSleepingTasksFinishInAboutOneSecond`, `fixedPoolMakesBlockingTasksWaitInTurn`, `everyTaskGetsItsOwnThread` и `thousandConsumersWaitOnQueueWithoutPool`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson03.examples.Lesson03ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса. Тест с десятью тысячами задач идёт около секунды.

## Задание

Нужно написать класс `BlockingTasks`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson03/BlockingTasks.java`.

Метод `runAll` запускает заданное число задач. Каждая задача спит заданное время. Метод возвращает число задач, которые завершились.

Метод `sumOfIndexes` запускает задачи с номерами от нуля. Задача с номером `i` спит заданное время и возвращает `i`. Метод возвращает сумму всех номеров.

Метод `countDistinctThreads` запускает задачи, и каждая запоминает идентификатор своего потока перед сном. Метод возвращает число разных потоков.

Используйте `Executors.newVirtualThreadPerTaskExecutor()` и `try` с ресурсами. Пул фиксированного размера не подходит, потому что тест на десять тысяч задач не уложится в срок.

Тест задания называется `Lesson03ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson03/Lesson03ExerciseTest.java`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson03.Lesson03ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson03ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все четыре теста зелёные. Тест на десять тысяч задач должен пройти меньше чем за восемь секунд.
