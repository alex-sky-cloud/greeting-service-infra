# `LinkageError` при запуске `Main` из IntelliJ IDEA

Документ разбирает ошибку `LinkageError occurred while loading main class ru.interview.loom.Main`. Она появляется, когда зелёная кнопка у метода `main` создаёт конфигурацию типа Application. Тесты из уроков эта ошибка не касается: их запускает Gradle.

## Название ошибки

Среда пишет короткую строку:

```text

Error: LinkageError occurred while loading main class ru.interview.loom.Main
```

Под ней лежит настоящая причина:

```text

java.lang.UnsupportedClassVersionError: ru/interview/loom/Main
has been compiled by a more recent version of the Java Runtime
(class file version 71.0), this version of the Java Runtime only
recognizes class file versions up to 61.0
```

`UnsupportedClassVersionError` — подкласс `LinkageError`. JVM не смогла загрузить класс, потому что номер версии в `.class` новее, чем умеет эта JVM.

Число `71.0` — class file Java 27. Число `61.0` — предел JDK 17. Код в методе `main` до запуска не доходит.

## Как это происходит

1. Gradle собирает модуль `loom-aggregator` **toolchain** на JDK 27. Это задано в `build.gradle`: `JavaLanguageVersion.of(27)`. Файл `Main.class` получает версию `71.0`.
2. Зелёная кнопка у `public static void main` не вызывает Gradle. IntelliJ IDEA создаёт конфигурацию типа Application с именем `ru.interview.loom.Main`.
3. В поле JRE эта конфигурация ставит `java SDK of 'loom-aggregator'`. Это SDK модуля в окне Project Structure, а не toolchain Gradle.
4. В этом репозитории Project SDK часто остаётся JDK 17. Модуль `loom-aggregator` наследует его. Application-раннер стартует JVM 17.
5. JVM 17 читает `Main.class` версии `71.0` и отказывается грузить класс. Отсюда `LinkageError`.

Две разные Java здесь не спорят про виртуальные потоки. Они спорят про номер class file.

## Почему раньше JDK выбирался сам

Раньше зелёная кнопка почти всегда стояла на тесте, а не на `main`.

Тест идёт через Gradle, потому что в настройках проекта стоит **Build and run using Gradle**. Задача Gradle берёт JDK 27 из toolchain сама. Поэтому тесты уроков запускались без ручного выбора JRE.

Конфигурация Application toolchain не читает. Она стартует SDK модуля. Пока вы запускали тесты, это поле не участвовало. Когда вы нажали Run у `Main.main()`, среда впервые пошла этим путём и взяла JDK 17.

Ручной выбор нужен только в этой Application-конфигурации. Если один раз поставить модулю SDK 27, следующее поле `java SDK of 'loom-aggregator'` тоже станет 27.

## Что исправить в конфигурации `ru.interview.loom.Main`

1. Откройте **Run | Edit Configurations** и выберите `ru.interview.loom.Main`.
2. В выпадающем списке JRE вместо `java SDK of 'loom-aggregator'` выберите JDK 27. В этом репозитории он лежит в `C:\Users\sky\.jdks\openjdk-27.0.1.1`.
3. Если JDK 27 в списке нет, добавьте его: **File | Project Structure | Platform Settings | SDKs | + | Add JDK** и укажите эту папку.
4. Чтобы зелёная кнопка снова не подставила 17, откройте **File | Project Structure | Project Settings | Modules**, модуль `loom-aggregator`, и поставьте SDK 27.
5. Нажмите **Apply** и запустите `main` снова.

Для виртуальных потоков флаг `--enable-preview` в эту конфигурацию не добавляйте. Метод `Thread.ofVirtual()` с Java 21 обычный API. Класс `Main` preview не использует.

## Когда `--enable-preview` нужен, а когда нет

`--enable-preview` включает **preview API** текущей версии JDK. Виртуальные потоки в Java 21 вышли из preview. В Java 27 метод `Thread.ofVirtual()` остаётся обычным API. Класс `Main` компилируется в class file `71.0` без preview-метки. JVM 27 запускает его без флага.

Флаг нужен другому API: `StructuredTaskScope` в Java 27 всё ещё preview (JEP 533). Без `--enable-preview` падает запуск Spring-приложения `LoomAggregatorApplication` и урока 8. Gradle уже передаёт этот флаг задачам `compileJava`, `test` и `bootRun`.

Две ошибки легко перепутать, потому что обе начинаются с `LinkageError` / `UnsupportedClassVersionError`.

| Запуск | Что не так | Что поставить |
|---|---|---|
| `Main.main()`, только `Thread.ofVirtual()` | JVM 17, class file 71.0 | JRE = JDK 27, без `--enable-preview` |
| `LoomAggregatorApplication` или код с `StructuredTaskScope` | JVM 27, но preview выключен | JRE = JDK 27 **и** `--enable-preview` |

Если оставить JDK 17 и добавить `--enable-preview`, ошибка `Main` не уйдёт. Флаг не повышает версию JVM.

## Как проверить, что исправилось

После смены JRE на 27 метод `main` завершается без `LinkageError`. Он создаёт один **virtual thread**, вызывает `join()` и выходит. Вывода в консоль у этого класса нет. Это нормально.
