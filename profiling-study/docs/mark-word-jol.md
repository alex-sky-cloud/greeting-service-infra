# **Mark word** объекта String и библиотека **JOL**

Класс `MarkWordJava` показывает, как JVM записывает **identity hash code** в **mark word** объекта `String`.

## Оглавление

1. [О чём документ](#about)
2. [Чем **JOL** отличается от **VisualVM** и **JMC**](#jol-vs-tools)
3. [Два объекта](#two-objects)
4. [Порядок работы метода **main**](#main-steps)
5. [Скачать **JOL**](#download-jol)
6. [Собрать класс](#build-class)
7. [Запустить класс](#run-class)
8. [Прочитать заголовок до **identityHashCode**](#header-before)
9. [Прочитать заголовок после **identityHashCode**](#header-after)
10. [Разбор битов **mark word**](#mark-word-bits)
11. [Поле **hash** и **identity hash code**](#hash-field)
12. [Запустить из **IntelliJ IDEA**](#intellij)
    1. [Ошибка **LinkageError**](#linkage-error)
    2. [Обратная совместимость](#compatibility)
    3. [Почему не весь курс в формате Java 17](#why-not-whole-course)
    4. [Настройка в `build.gradle`](#build-gradle)
    5. [Проверить формат классов](#check-class-format)
    6. [Запуск на **JDK** 17](#run-jdk17)
    7. [Вывод на **JDK** 27](#output-jdk27)
    8. [Разбор битов на **JDK** 27](#bits-jdk27)
13. [Источник](#sources)

<a id="about"></a>

## О чём документ

1. Каждый объект в **куче** начинается с заголовка. Первое слово заголовка — **mark word**.
2. **Mark word** хранит служебные биты объекта: состояние блокировки, возраст объекта и **identity hash code**.
3. JVM не записывает **identity hash code** при создании объекта. JVM вычисляет это число при первом вызове `System.identityHashCode` или непереопределённого `Object.hashCode` и только тогда записывает его в **mark word**.
4. Библиотека **JOL** читает заголовок живого объекта и печатает **mark word**. Поэтому вывод **JOL** до и после вызова `System.identityHashCode` показывает, когда в заголовке появляется хэш.

<a id="jol-vs-tools"></a>

## Чем **JOL** отличается от **VisualVM** и **JMC**

- **VisualVM** читает **дамп кучи** в файле **hprof**. Файл **hprof** не хранит заголовок объекта, поэтому **VisualVM** не показывает **mark word**.
- **JMC** открывает **hprof** плагином **JOverflow** и тоже не показывает **mark word**. Запись **JFR** не содержит заголовков объектов.
- **JOL** работает внутри запущенной JVM. **JOL** читает память живого объекта, поэтому видит **mark word**.

<a id="two-objects"></a>

## Два объекта

- Переменная `literal` хранит объект **литерала** `"java"` из **string pool**.
- Переменная `created` хранит объект **new String**("java").

Исходный файл класса — `profiling-study/src/main/java/com/example/profcourse/stringpool/MarkWordJava.java`. Класс лежит в том же пакете `com.example.profcourse.stringpool`, что и класс `NewStringJava`.

<a id="main-steps"></a>

## Порядок работы метода **main**

1. Метод `main` создаёт оба объекта `String`.
2. Метод `printLayout` печатает заголовок каждого объекта до вызова `System.identityHashCode`.
3. Метод `main` вызывает `System.identityHashCode` для обоих объектов и печатает два числа.
4. Метод `printLayout` снова печатает заголовок каждого объекта.

Метод `printLayout` вызывает `ClassLayout.parseInstance(text).toPrintable()`.

`ClassLayout` — класс библиотеки **JOL**. Класс `ClassLayout` описывает раскладку объекта в памяти: заголовок, поля и выравнивание.

`parseInstance` — метод класса `ClassLayout`. Метод читает раскладку конкретного объекта, а не только его класса. Поэтому в выводе есть текущее значение **mark word**.

`toPrintable` — метод класса `ClassLayout`. Метод возвращает раскладку объекта в виде таблицы.

<a id="download-jol"></a>

## Скачать **JOL**

Нужен **JDK** 17, каталог `/c/jdk-17`. Библиотека **JOL** лежит в **Maven Central** как файл `jol-core-0.17.jar`.

1. Откройте Git Bash.
2. Выполните команды ниже.

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study
mkdir -p lib
curl -L -o lib/jol-core-0.17.jar https://repo.maven.apache.org/maven2/org/openjdk/jol/jol-core/0.17/jol-core-0.17.jar
ls -l lib
```

`cd` — делает текущим каталог проекта.

`-p` — ключ команды `mkdir`. Ключ создаёт недостающие каталоги и не завершает команду ошибкой, если каталог уже есть.

**curl** — консольная утилита для загрузки файлов по сети.

`-L` — ключ утилиты **curl**. Ключ заставляет **curl** идти по перенаправлениям сервера.

`-o` — ключ утилиты **curl**. Ключ записывает загруженный файл по пути `lib/jol-core-0.17.jar`.

`ls -l lib` — печатает файлы каталога `lib` с размером.

3. Сверьте вывод. Размер файла `jol-core-0.17.jar` — `116554` байт.

```text
-rw-r--r-- 1 sky 197121 116554 ноя 30 12:13 jol-core-0.17.jar
```

В `build.gradle` есть зависимость `implementation 'org.openjdk.jol:jol-core:0.17'`. Gradle скачивает эту библиотеку сам, поэтому сборка `./gradlew classes` компилирует класс `MarkWordJava`. Файл `lib/jol-core-0.17.jar` нужен для ручной сборки командами **javac** и **java** ниже.

<a id="build-class"></a>

## Собрать класс

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study
mkdir -p build/stringpool
/c/jdk-17/bin/javac -encoding UTF-8 -cp lib/jol-core-0.17.jar -d build/stringpool src/main/java/com/example/profcourse/stringpool/MarkWordJava.java
```

**javac** — утилита **JDK**. Утилита **javac** компилирует файл `MarkWordJava.java` в класс.

`-encoding UTF-8` — ключ утилиты **javac**. Ключ задаёт чтение исходного файла в кодировке UTF-8.

`-cp` — ключ утилиты **javac**. Ключ указывает файл `lib/jol-core-0.17.jar`, где лежит класс `ClassLayout`.

`-d` — ключ утилиты **javac**. Ключ записывает класс в каталог `build/stringpool`.

<a id="run-class"></a>

## Запустить класс

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study
/c/jdk-17/bin/java -Djdk.attach.allowAttachSelf -cp 'build/stringpool;lib/jol-core-0.17.jar' com.example.profcourse.stringpool.MarkWordJava
```

**java** — утилита **JDK**. Утилита **java** запускает класс `MarkWordJava`.

`-Djdk.attach.allowAttachSelf` — системное свойство JVM. Свойство разрешает **JOL** подключиться к собственной JVM как агент.

`-cp` — ключ утилиты **java**. Ключ указывает каталог `build/stringpool` с классом `MarkWordJava` и файл `lib/jol-core-0.17.jar` с библиотекой **JOL**.

`;` — разделитель путей в ключе `-cp` для Windows-версии Java. Разделитель `:` Windows-версия Java не понимает, и запуск завершается ошибкой `ClassNotFoundException`.

Без свойства `-Djdk.attach.allowAttachSelf` **JOL** печатает предупреждение ниже. Таблица **mark word** всё равно печатается.

```text
# WARNING: Unable to get Instrumentation. Dynamic Attach failed. You may add this JAR as -javaagent manually, or supply -Djdk.attach.allowAttachSelf
```

<a id="header-before"></a>

## Прочитать заголовок до **identityHashCode**

Первая таблица — объект `created` сразу после **new String**("java").

```text
**** created before identityHashCode
java.lang.String object internals:
OFF  SZ      TYPE DESCRIPTION               VALUE
  0   8           (object header: mark)     0x0000000000000001 (non-biasable; age: 0)
  8   4           (object header: class)    0x0000e270
 12   4       int String.hash               0
 16   1      byte String.coder              0
 17   1   boolean String.hashIsZero         false
 18   2           (alignment/padding gap)
 20   4    byte[] String.value              [106, 97, 118, 97]
Instance size: 24 bytes
```

`OFF` — смещение поля от начала объекта в байтах.

`SZ` — размер поля в байтах.

`object header: mark` — **mark word**. Слово занимает 8 байт со смещения 0.

`object header: class` — указатель на класс объекта. Указатель занимает 4 байта, потому что JVM сжимает указатели на классы.

`0x0000000000000001` — значение **mark word**. Хэша в этом значении нет. Младшие биты `01` значат, что объект не заблокирован.

`non-biasable` — **biased locking** для объекта выключен. В **JDK** 17 **biased locking** выключен по умолчанию.

`age: 0` — возраст объекта. Число показывает, сколько сборок мусора объект пережил в молодом поколении.

`String.value` — массив `byte[]` с буквами `j`, `a`, `v`, `a`. Числа `106`, `97`, `118`, `97` — коды этих букв.

Таблица `literal before identityHashCode` выглядит так же. В **mark word** объекта **литерала** тоже `0x0000000000000001`.

<a id="header-after"></a>

## Прочитать заголовок после **identityHashCode**

Метод `main` печатает два числа **identity hash code**.

```text
identity created: 55909012 (hex 3551a94)
identity literal: 1394336709 (hex 531be3c5)
```

При новом запуске числа могут быть другими. Число `identity created` и число `identity literal` в одном запуске отличаются друг от друга.

После вызова `System.identityHashCode` таблицы меняются только в строке `object header: mark`.

```text
**** created after identityHashCode
  0   8           (object header: mark)     0x00000003551a9401 (hash: 0x03551a94; age: 0)

**** literal after identityHashCode
  0   8           (object header: mark)     0x000000531be3c501 (hash: 0x531be3c5; age: 0)
```

`hash: 0x03551a94` — **JOL** достала **identity hash code** из **mark word** и напечатала его отдельно. Число `0x03551a94` равно числу `3551a94` из строки `identity created`.

В **mark word** `0x00000003551a9401` цифры `3551a94` стоят перед последними двумя шестнадцатеричными цифрами `01`. Цифры `01` — служебные биты блокировки и возраста.

<a id="mark-word-bits"></a>

## Разбор битов **mark word**

На 64-битной JVM у обычного объекта **mark word** делится на поля. Ниже разбор **mark word** объекта `created` после вызова `System.identityHashCode`.

```text

mark        = 0000 0000 0000 0000 0000 0000 0000 0011  0101 0101 0001 1010 1001 0100 0000 0001 // 0x00000003551a9401
lock        = 01                                     // биты 0–1, значение 1: объект не заблокирован
biased_lock = 0                                      // бит 2, значение 0: biased locking выключен
age         = 0000                                   // биты 3–6, значение 0: объект не пережил ни одной сборки мусора
unused_gap  = 0                                      // бит 7, не используется
hash        = 000 0011 0101 0101 0001 1010 1001 0100 // биты 8–38, значение 55909012
unused      = 0000 0000 0000 0000 0000 0000 0        // биты 39–63, не используются
```

В десятичной записи биты 8–38 дают `55909012`. Это то же число, которое метод `main` напечатал в строке `identity created`.

<a id="hash-field"></a>

## Поле **hash** и **identity hash code**

Поле `String.hash` во всех таблицах равно `0`.

- Поле `String.hash` — кэш метода `hashCode()` класса **String**. Метод `hashCode()` считает число по буквам и записывает его в поле `String.hash` при первом вызове.
- Класс `MarkWordJava` не вызывает `hashCode()`, поэтому поле `String.hash` остаётся `0`.
- **Identity hash code** хранится не в поле `String.hash`, а в **mark word** заголовка объекта.

<a id="intellij"></a>

## Запустить из **IntelliJ IDEA**

<a id="linkage-error"></a>

### Ошибка **LinkageError**

Обычный запуск класса `MarkWordJava` из **IntelliJ IDEA** завершается ошибкой ниже.

```text
Error: LinkageError occurred while loading main class com.example.profcourse.stringpool.MarkWordJava
	java.lang.UnsupportedClassVersionError: com/example/profcourse/stringpool/MarkWordJava has been compiled by a more recent version of the Java Runtime (class file version 71.0), this version of the Java Runtime only recognizes class file versions up to 61.0
```

1. **IntelliJ IDEA** собирает проект через Gradle. Раньше в `build.gradle` для всего проекта стояло `options.release = 27`, поэтому Gradle записывал класс `MarkWordJava` в формате Java 27. Версия файла класса — `71`.
2. Run configuration `MarkWordJava` запускала класс на **JDK** модуля, а не на **JDK** 27. Текст ошибки выше получен запуском на **JDK** 17, поэтому в нём версия `61`. **JDK** 21 печатает версию `65`.
3. Старая JVM не умеет читать класс новой версии и бросает **exception** `UnsupportedClassVersionError`. Класс `UnsupportedClassVersionError` — наследник `LinkageError`, поэтому **IntelliJ IDEA** пишет `LinkageError`.

<a id="compatibility"></a>

### Обратная совместимость

Компилятор **javac** записывает в каждый файл `.class` номер версии формата. У Java 17 этот номер равен `61`, у Java 21 — `65`, у Java 27 — `71`.

JVM при загрузке класса читает этот номер и сравнивает его с самым большим номером, который она знает.

1. Если номер в файле `.class` меньше или равен номеру JVM, JVM загружает класс. Например, JVM из **JDK** 27 знает номера до `71` включительно. Поэтому она загружает класс с номером `61`, собранный для Java 17.
2. Если номер в файле `.class` больше номера JVM, JVM отказывается загружать класс. Например, JVM из **JDK** 17 знает номера только до `61`. Класс с номером `71` может вызывать методы, которых в Java 17 ещё нет. Поэтому JVM из **JDK** 17 бросает **exception** `UnsupportedClassVersionError`.

Номер в файле `.class` выбирает не установленный **JDK**, а ключ `--release` компилятора **javac**. В Gradle этот ключ задаёт настройка `options.release`.

Ключ `--release 17` делает две вещи.

1. Ключ запрещает коду вызывать методы, которых нет в Java 17. Если код вызывает такой метод, **javac** останавливает сборку ошибкой.
2. Ключ записывает в файл `.class` номер `61`.

Поэтому **JDK** 27 с ключом `--release 17` собирает класс, который запускается на **JDK** 17, **JDK** 21 и **JDK** 27.

Итог: для запуска на старом **JDK** не нужно ставить новый **JDK**. Нужно собрать класс с ключом `--release`, равным самой старой версии Java, на которой класс должен работать.

<a id="why-not-whole-course"></a>

### Почему не весь курс в формате Java 17

Весь курс опустить до `options.release = 17` нельзя.

- Класс `com.example.profcourse.lab.LabApp` вызывает `Thread.ofPlatform()`.
- Метод `Thread.ofPlatform()` появился в Java 21.
- **javac** с ключом `--release 17` останавливает сборку ошибкой `cannot find symbol` на вызове `Thread.ofPlatform()`.

Пакет `com.example.profcourse.stringpool` использует только API Java 17. От пакета `stringpool` не зависит ни один другой класс курса. Поэтому только пакет `stringpool` собирается отдельно в формате Java 17.

<a id="build-gradle"></a>

### Настройка в `build.gradle`

```groovy
// Пакет stringpool запускают на JDK 17 и выше, поэтому его классы собираются в формате Java 17.
def stringpoolSources = 'com/example/profcourse/stringpool/**'
def stringpoolClassesDir = layout.buildDirectory.dir('classes/java/stringpool')

tasks.named('compileJava') {
    exclude stringpoolSources
}

def compileStringpoolJava = tasks.register('compileStringpoolJava', JavaCompile) {
    source = sourceSets.main.java
    include stringpoolSources
    classpath = sourceSets.main.compileClasspath
    destinationDirectory = stringpoolClassesDir
    options.release = 17
}

sourceSets.main.output.dir(stringpoolClassesDir, builtBy: compileStringpoolJava)
```

1. `exclude stringpoolSources` — задача `compileJava` больше не компилирует пакет `stringpool`. Остальной курс Gradle по-прежнему собирает в формате Java 27.
2. `compileStringpoolJava` — отдельная задача Gradle типа `JavaCompile`. Задача компилирует только файлы пакета `stringpool`.
3. `classpath = sourceSets.main.compileClasspath` — задача видит те же библиотеки, что и основной код, в том числе `jol-core-0.17.jar`.
4. `destinationDirectory` — задача пишет классы в каталог `build/classes/java/stringpool`.
5. `options.release = 17` — задача пишет классы в формате Java 17. Версия файла класса — `61`.
6. `sourceSets.main.output.dir` — Gradle добавляет каталог `build/classes/java/stringpool` в runtime classpath модуля `main`. **IntelliJ IDEA** берёт этот classpath при запуске класса из модуля `profiling-study.main`.

<a id="check-class-format"></a>

### Проверить формат классов

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study
./gradlew classes
od -An -j6 -N2 -tu1 build/classes/java/stringpool/com/example/profcourse/stringpool/MarkWordJava.class
od -An -j6 -N2 -tu1 build/classes/java/main/com/example/profcourse/lab/LabApp.class
```

`./gradlew classes` — задача Gradle. Задача компилирует основной код и пакет `stringpool`.

**od** — утилита для печати байтов файла.

`-An -j6 -N2 -tu1` — ключи утилиты **od**. Ключи пропускают 6 байт от начала файла и печатают следующие 2 байта как числа без адреса. В этих двух байтах файл класса хранит версию формата.

```text
   0  61
   0  71
```

- `61` у класса `MarkWordJava` — формат Java 17.
- `71` у класса `LabApp` — формат Java 27.

<a id="run-jdk17"></a>

### Запуск на **JDK** 17

В каталоге `.run` в корне проекта лежит run configuration `MarkWordJava JDK 17`. Файл конфигурации — `.run/MarkWordJava JDK 17.run.xml`.

1. В окне **Gradle** справа нажмите **Reload All Gradle Projects**. После этого модуль `profiling-study.main` видит библиотеку `jol-core-0.17.jar` и каталог `build/classes/java/stringpool`.
2. В списке конфигураций вверху выберите `MarkWordJava JDK 17`.
3. Нажмите **Run**.

Run configuration `MarkWordJava JDK 17` задаёт три настройки.

- `JRE` — каталог `C:/jdk-17`.
- `-Djdk.attach.allowAttachSelf` — системное свойство JVM. Свойство разрешает **JOL** подключиться к собственной JVM как агент.
- `-XX:+EnableDynamicAgentLoading` — ключ JVM. На **JDK** 21 и новее ключ убирает предупреждение `A Java agent has been loaded dynamically`. **JDK** 17 этот ключ тоже принимает.

Ту же настройку можно сделать вручную: **Run → Edit Configurations**, конфигурация `MarkWordJava`, поле **JRE** и поле **VM options**. В поле **JRE** подходит любой **JDK** от 17 и новее, например `ms-21.0.10`.

На **JDK** 17 и **JDK** 21 вывод совпадает по виду с примерами из разделов «Прочитать заголовок до **identityHashCode**» и «Прочитать заголовок после **identityHashCode**». Числа хэша на разных **JDK** и при новых запусках могут отличаться от чисел в примерах.

<a id="output-jdk27"></a>

### Вывод на **JDK** 27

Класс в формате Java 17 запускается и на **JDK** 27. На **JDK** 27 вывод отличается от вывода на **JDK** 17.

```text
**** created before identityHashCode
  0   8           (object header: mark)     0x0018e80000000011 (Lilliput)
  8   4       int String.hash               3254818

identity created: 238157928 (hex e320068)

**** created after identityHashCode
  0   8           (object header: mark)     0x0018e87190034011 (Lilliput)
  8   4       int String.hash               3254818
```

- `Lilliput` — **JOL** так называет **compact object headers**. В **JDK** 27 флаг `UseCompactObjectHeaders` включён по умолчанию.
- Строки `object header: class` в таблице нет. При **compact object headers** JVM хранит номер класса внутри **mark word**, поэтому заголовок занимает 8 байт вместо 12.
- **JOL** 0.17 вышла в 2023 году и не умеет разбирать **mark word** **JDK** 27. Поэтому в скобках нет подписи `hash:`. Хэш всё равно лежит в **mark word**, его видно по битам.
- Поле `String.hash` уже равно `3254818` до вызова `hashCode()` в классе `MarkWordJava`. На **JDK** 27 у **литерала** `"java"` поле `hash` заполнено ещё до запуска метода `main`. Конструктор `String(String)` копирует поле `hash` из исходной строки, поэтому у объекта `created` то же значение.
- Предупреждения `sun.misc.Unsafe` в выводе относятся к **JOL** 0.17. Предупреждения не мешают таблице.

<a id="bits-jdk27"></a>

### Разбор битов на **JDK** 27

Ниже разбор **mark word** объекта `created` после вызова `System.identityHashCode`. На **JDK** 27 хэш начинается с бита 11, а не с бита 8, потому что между возрастом и хэшем стоят четыре бита `valhalla`.

```text

mark      = 0000 0000 0001 1000 1110 1000 0111 0001  1001 0000 0000 0011 0100 0000 0001 0001 // 0x0018e87190034011
lock      = 01                                      // биты 0–1, значение 1: объект не заблокирован
self_fwd  = 0                                       // бит 2, нужен сборщику мусора при перемещении объекта
age       = 0010                                    // биты 3–6, значение 2: объект пережил две сборки мусора
valhalla  = 0000                                    // биты 7–10, зарезервированы
hash      = 000 1110 0011 0010 0000 0000 0110 1000  // биты 11–41, значение 238157928
klass     = 00 0000 0000 0110 0011 1010             // биты 42–63, значение 1594: номер класса java.lang.String
```

В десятичной записи биты 11–41 дают `238157928`. Это то же число, которое метод `main` напечатал в строке `identity created`.

До вызова `System.identityHashCode` **mark word** объекта `created` равен `0x0018e80000000011`. Биты 11–41 в нём нулевые, хэша нет.

Флаг `-XX:-UseCompactObjectHeaders` возвращает строку `object header: class`. Однако **JOL** 0.17 и с этим флагом печатает неверное число в подписи `hash:`, потому что ищет хэш с бита 8. Число из строки `identity created` по-прежнему лежит в битах 11–41.

<a id="sources"></a>

## Источник

Библиотека **JOL** читает раскладку живого объекта, поэтому она точнее утилит, которые работают по **дампу кучи**.

https://github.com/openjdk/jol

**Цитата:**

> JOL (Java Object Layout) is the tiny toolbox to analyze object layout in JVMs. These tools are using Unsafe, JVMTI, and Serviceability Agent (SA) heavily to decode the actual object layout, footprint, and references. This makes JOL much more accurate than other tools relying on heap dumps, specification assumptions, etc.

**Перевод:**

> JOL (Java Object Layout) — небольшой набор инструментов для анализа раскладки объектов в JVM. Эти инструменты активно используют Unsafe, JVMTI и Serviceability Agent (SA), чтобы расшифровать фактическую раскладку объектов, занимаемую память и ссылки. Поэтому JOL гораздо точнее других инструментов, которые опираются на дампы кучи, предположения из спецификации и т. п.

HotSpot хранит **identity hash code** в **mark word**, и байты хэша видны в заголовке после вычисления.

https://github.com/openjdk/jol/blob/master/jol-samples/src/main/java/org/openjdk/jol/samples/JOLSample_15_IdentityHashCode.java

**Цитата:**

> The identity hash code, once computed, should stay the same. HotSpot opts to store the hash code in the mark word as well. You can clearly see the hash code bytes in the header once it was computed.

**Перевод:**

> Identity hash code, однажды вычисленный, должен оставаться неизменным. HotSpot хранит этот хэш-код в mark word. Байты хэш-кода хорошо видны в заголовке, после того как хэш-код вычислен.

Раскладку полей **mark word** описывает исходный файл HotSpot `markWord.hpp` в **JDK** 17.

https://github.com/openjdk/jdk17u/blob/master/src/hotspot/share/oops/markWord.hpp

**Цитата:**

> The markWord describes the header of an object.
>
> 64 bits:
>
> unused:25 hash:31 -->| unused_gap:1   age:4    biased_lock:1 lock:2 (normal object)
>
> hash contains the identity hash value: largest value is 31 bits, see os::random().

**Перевод:**

> markWord описывает заголовок объекта.
>
> 64 бита:
>
> unused:25 hash:31 -->| unused_gap:1   age:4    biased_lock:1 lock:2 (обычный объект)
>
> hash содержит значение identity hash: наибольшее значение занимает 31 бит, см. os::random().

Раскладку **mark word** с **compact object headers** описывает тот же файл `markWord.hpp` в основной ветке **JDK**. Разбор битов выше совпал с числом `identity created` из вывода программы на **JDK** 27.

https://github.com/openjdk/jdk/blob/master/src/hotspot/share/oops/markWord.hpp

**Цитата:**

> 64 bits (without compact headers):
>
> unused:22  hash:31  valhalla:4  age:4  self-fwd:1  lock:2
>
> 64 bits (with compact headers):
>
> klass:22   hash:31  valhalla:4  age:4  self-fwd:1  lock:2

**Перевод:**

> 64 бита (без compact headers):
>
> unused:22  hash:31  valhalla:4  age:4  self-fwd:1  lock:2
>
> 64 бита (с compact headers):
>
> klass:22   hash:31  valhalla:4  age:4  self-fwd:1  lock:2
