# Урок 5: как тест проверяет pinning в отдельной JVM

<a id="toc"></a>

## Оглавление

- [1. Что проверяет тест урока 5](#test-goal)
- [2. Как устроен опыт в классе PinProbe](#pinprobe)
- [3. Почему опыту нужен ровно один carrier thread](#single-carrier)
- [4. Почему опыт запускается во второй JVM](#second-jvm)
- [5. Как SingleCarrierRunner запускает вторую JVM](#runner)
- [6. Как результат попадает обратно в тест](#stdout)
- [7. Метод run с комментариями](#run-method)
- [8. Схема всего процесса](#diagram)
- [9. Та же команда в терминале](#terminal)
- [10. Что покажет опыт на JDK 27](#jdk27)
- [11. Выводы](#conclusions)

<a id="test-goal"></a>

## 1. Что проверяет тест урока 5

[↑ К оглавлению](#toc)

Урок 5 рассказывает про **pinning**. Чтобы понять тест, сначала нужны три термина.

- **Virtual thread** выполняет код не сам. Для этого JVM сажает его на обычный поток. Такой поток называется **carrier thread**.
- Когда **virtual thread** засыпает, он обычно освобождает свой **carrier thread**. Это называется **unmount**. Освободившийся **carrier thread** берёт другой **virtual thread**.
- **Pinning** означает, что **virtual thread** не может освободить **carrier thread**. Он спит и держит его занятым. Другие **virtual threads** в это время ждут.

На JDK 21 **pinning** возникает, когда **virtual thread** засыпает внутри блока `synchronized`. Если он засыпает внутри `ReentrantLock`, **pinning** не возникает.

Тест урока 5 должен показать эту разницу на практике.

**Выводы**

- Тест сравнивает две блокировки: `synchronized` и `ReentrantLock`.
- Тест проверяет, освобождает ли спящий **virtual thread** свой **carrier thread**.

<a id="pinprobe"></a>

## 2. Как устроен опыт в классе PinProbe

[↑ К оглавлению](#toc)

Разницу между блокировками тест измеряет по времени. Это измерение выполняет класс `PinProbe`. Дальше мы называем его работу опытом.

Опыт идёт так:

- `PinProbe` запускает 4 **virtual threads**.
- Каждый **virtual thread** входит в свою блокировку и спит в ней 300 мс.
- У каждого потока своя блокировка. Поэтому потоки не ждут друг друга из-за самой блокировки.
- Когда все 4 потока закончат, `PinProbe` печатает общее время в миллисекундах.

Какую блокировку брать, `PinProbe` узнаёт из аргумента командной строки:

- аргумент `synchronized` означает, что каждый поток спит внутри блока `synchronized`;
- аргумент `lock` означает, что каждый поток спит внутри `ReentrantLock`.

Время показывает, был ли **pinning**:

- Без **pinning** все 4 потока спят одновременно. Общее время около 300 мс.
- С **pinning** потоки спят по очереди. Общее время около 4 × 300 = 1200 мс.

**Выводы**

- `PinProbe` — это опыт: 4 **virtual threads** спят по 300 мс внутри выбранной блокировки.
- Около 300 мс означает, что **pinning** не было.
- Около 1200 мс означает, что **pinning** был.

<a id="single-carrier"></a>

## 3. Почему опыту нужен ровно один carrier thread

[↑ К оглавлению](#toc)

**Carrier threads** живут в **scheduler**. **Scheduler** — это пул потоков внутри JVM, который сажает **virtual threads** на **carrier threads**. По умолчанию **carrier threads** в нём столько, сколько ядер у процессора.

Допустим, у процессора 8 ядер. Тогда в опыте получится так:

- 4 **virtual threads** сразу садятся на 4 разных **carrier threads**.
- Даже с **pinning** каждый поток спит на своём **carrier thread**. Ждать никому не нужно.
- Общее время около 300 мс в обоих случаях.
- Тест не видит разницы между `synchronized` и `ReentrantLock`.

Поэтому **carrier thread** должен быть один. Тогда опыт работает так:

- С **pinning** первый поток спит и держит единственный **carrier thread**. Остальные три ждут. Время около 1200 мс.
- Без **pinning** первый поток засыпает и освобождает **carrier thread**. Следующий поток садится на него и тоже засыпает. Все четыре спят одновременно. Время около 300 мс.

**Выводы**

- Если **carrier threads** много, время одинаковое и **pinning** не виден.
- Если **carrier thread** один, **pinning** даёт очередь и время растёт в 4 раза.

<a id="second-jvm"></a>

## 4. Почему опыт запускается во второй JVM

[↑ К оглавлению](#toc)

Число **carrier threads** задаёт системное свойство `jdk.virtualThreadScheduler.parallelism`. Значение передают флагом при запуске JVM:

```
-Djdk.virtualThreadScheduler.parallelism=1
```

JVM читает это свойство один раз. Это происходит, когда JVM создаёт **scheduler**. После этого изменить число **carrier threads** нельзя.

Тесты выполняются в JVM, которую запустил Gradle. Эта JVM стартовала без нашего флага. Её **scheduler** уже создан с числом **carrier threads** по числу ядер. Из теста это уже не поменять.

Поэтому тест запускает новую, вторую JVM с нужным флагом. Опыт `PinProbe` выполняется в этой второй JVM.

**Выводы**

- Число **carrier threads** задаётся только при старте JVM.
- JVM с тестами уже запущена, поэтому для опыта нужна вторая JVM.

<a id="runner"></a>

## 5. Как SingleCarrierRunner запускает вторую JVM

[↑ К оглавлению](#toc)

Вторую JVM запускает класс `SingleCarrierRunner`. Для этого он использует два стандартных класса из пакета `java.lang`.

- `ProcessBuilder` собирает команду операционной системы и запускает её. Это то же самое, что набрать команду в терминале.
- `Process` — это запущенная программа. Через него тест читает вывод программы и ждёт её завершения.

Команда для второй JVM состоит из четырёх частей:

- Путь к программе `java`. Его берут из свойства `java.home`. Это папка JDK, на котором идут тесты. Так вторая JVM будет той же версии, что и первая.
- Флаги `parallelism=1` и `maxPoolSize=1`. Первый оставляет один **carrier thread**. Второй запрещает **scheduler** добавлять новые **carrier threads**.
- Флаг `-cp` со значением свойства `java.class.path`. Это **classpath**, то есть список папок, где JVM ищет скомпилированные классы. Вторая JVM получает тот же **classpath**, что и тесты, и поэтому находит класс `PinProbe`.
- Имя класса `PinProbe` и аргумент `synchronized` или `lock`.

**Выводы**

- `ProcessBuilder` запускает вторую JVM так же, как команда в терминале.
- Вторая JVM получает тот же JDK, тот же **classpath** и один **carrier thread**.

<a id="stdout"></a>

## 6. Как результат попадает обратно в тест

[↑ К оглавлению](#toc)

Вторая JVM — это отдельная программа. У неё своя память. Вернуть число в тест как обычный результат метода она не может.

Поэтому результат передаётся текстом:

- `PinProbe` печатает время в консоль, например `1216`. Консольный вывод программы называется **stdout**.
- `SingleCarrierRunner` читает этот текст через `Process`.
- `SingleCarrierRunner` превращает текст в число, а число в `Duration`.
- Тест получает `Duration` и сравнивает время двух блокировок.

**Выводы**

- Две JVM не делят память.
- Результат опыта идёт из второй JVM в тест через **stdout**.

<a id="run-method"></a>

## 7. Метод run с комментариями

[↑ К оглавлению](#toc)

Метод `run` делает всё, что описано в разделах 4–6. Аргумент `mode` — это выбор блокировки: `synchronized` или `lock`.

```java
static Duration run(String mode) throws IOException, InterruptedException {
    // Путь к программе java из того же JDK, на котором идут тесты
    String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    // Собираем команду для второй JVM и запускаем её
    Process process = new ProcessBuilder(java,
            // Во второй JVM будет один carrier thread
            "-Djdk.virtualThreadScheduler.parallelism=1",
            // Scheduler не сможет добавить второй carrier thread
            "-Djdk.virtualThreadScheduler.maxPoolSize=1",
            // Тот же classpath, что у тестов, чтобы вторая JVM нашла PinProbe
            "-cp", System.getProperty("java.class.path"),
            // Класс с опытом и выбранная блокировка
            PinProbe.class.getName(), mode)
            // Сообщения об ошибках идут в тот же вывод, что и результат
            .redirectErrorStream(true)
            .start();
    // Читаем всё, что напечатал PinProbe. Это время в миллисекундах
    String output = new String(process.getInputStream().readAllBytes()).trim();
    // Если вторая JVM не закончила за 60 секунд или упала, тест получает исключение
    if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
        throw new IllegalStateException("Проба завершилась с ошибкой: " + output);
    }
    // Превращаем текст в число, а число в Duration
    return Duration.ofMillis(Long.parseLong(output));
}
```

<a id="diagram"></a>

## 8. Схема всего процесса

[↑ К оглавлению](#toc)

![Тест запускает вторую JVM с одним carrier thread и получает время через stdout](images/single-carrier-runner-process.png)

Схему читаем по шагам:

1. Gradle запускает тест урока 5 в первой JVM.
2. Тест вызывает `SingleCarrierRunner.run("synchronized")`.
3. `ProcessBuilder` собирает команду и запускает вторую JVM.
4. Во второй JVM один **carrier thread** и 4 **virtual threads**.
5. `PinProbe` печатает время в **stdout**.
6. `run` читает текст, делает `Duration` и возвращает его в тест.

<a id="terminal"></a>

## 9. Та же команда в терминале

[↑ К оглавлению](#toc)

Опыт можно запустить и вручную, без теста. Сначала нужно собрать тестовые классы через `gradlew testClasses`. Потом из корня проекта выполнить команду:

```
java -Djdk.virtualThreadScheduler.parallelism=1 -Djdk.virtualThreadScheduler.maxPoolSize=1 -cp build/classes/java/test ru.interview.loom.lessons.lesson05.examples.PinProbe synchronized
```

Команда напечатает одно число. Это общее время опыта в миллисекундах.

<a id="jdk27"></a>

## 10. Что покажет опыт на JDK 27

[↑ К оглавлению](#toc)

**Pinning** внутри `synchronized` есть только до Java 24. JEP 491 в Java 24 убрал его. Теперь **virtual thread** освобождает **carrier thread** и внутри `synchronized`.

Поэтому результат опыта зависит от версии JDK:

- на JDK 21 `synchronized` даёт около 1200 мс, а `ReentrantLock` около 300 мс;
- на JDK 27 оба варианта дают около 300 мс.

**Выводы**

- Разницу между блокировками опыт показывает только на JDK 21.
- На JDK 27 одинаковое время — это правильный результат, а не ошибка теста.

<a id="conclusions"></a>

## 11. Выводы

[↑ К оглавлению](#toc)

- Тест урока 5 проверяет, вызывает ли сон внутри `synchronized` **pinning**.
- Опыт `PinProbe` измеряет время 4 **virtual threads**, которые спят по 300 мс внутри блокировки.
- **Pinning** виден по времени, только если **carrier thread** один.
- Число **carrier threads** задаётся при старте JVM, поэтому опыт идёт во второй JVM.
- `SingleCarrierRunner` запускает вторую JVM через `ProcessBuilder` и читает результат из **stdout**.
