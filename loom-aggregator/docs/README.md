# Уроки по **virtual threads**

Эти уроки учат работать с **virtual threads** на практике. Они построены на проекте loom-aggregator. Теория лежит в папке `docs`. Тесты к урокам лежат в `src/test/java`. Запускать приложение для уроков не нужно.

<a id="toc"></a>
## Оглавление

- [Как пользоваться](#readme-kak-polzovatsya)
- [Уроки](#readme-uroki)
- [Где что лежит](#readme-gde-chto-lezhit)
- [Почему заготовки лежат в src/main](#readme-pochemu-zagotovki-lezhat-v-src-main)
- [Как устроены тесты заданий](#readme-kak-ustroeny-testy-zadaniy)
- [Команды для Windows](#readme-komandy-dlya-windows)
- [IntelliJ IDEA](#readme-intellij-idea)
- [Версии](#readme-versii)
- [Решения](#readme-resheniya)

<a id="readme-kak-polzovatsya"></a>
## Как пользоваться

1. Прочитайте урок. Теория идёт тезисами, и после каждого тезиса стоит короткий пример.
2. Запустите примеры урока. Они уже зелёные. Каждый тест доказывает один тезис.
3. Откройте тест примера и поменяйте число или утверждение. Посмотрите, как тест падает, и верните как было.
4. Решите задание. Откройте класс заготовку и замените `throw new UnsupportedOperationException("TODO")` своим кодом.
5. Запустите тест задания. Пока заготовка не готова, он падает. Зелёный тест значит, что задание принято.
6. Когда урок пройден, пришлите решение на проверку.

[↑ К оглавлению](#toc)

<a id="readme-uroki"></a>
## Уроки

1. [**virtual thread** и **platform thread**](01-virtual-vs-platform-thread.md). **carrier thread**, **mount** и **unmount**.
2. [Способы создать **virtual thread**](02-creating-virtual-threads.md). `Thread.ofVirtual`, `Thread.startVirtualThread`, `Executors.newVirtualThreadPerTaskExecutor`.
3. [Много **blocking** задач и почему **thread pool** не нужен](03-many-blocking-tasks.md). Десять тысяч задач со сном.
4. [Ограничение параллелизма через `Semaphore`](04-limiting-concurrency-semaphore.md). **permit** и `finally`.
5. [**pinning**, `synchronized` и `ReentrantLock`](05-pinning-synchronized-reentrantlock.md). Что изменил JEP 491 в Java 24.
6. [ThreadLocal и ScopedValue](06-threadlocal-and-scopedvalue.md). Стабильный `ScopedValue` с Java 25.
7. [Агрегация нескольких вызовов с общим **timeout**](07-aggregation-with-timeout-futures.md). `ExecutorService` и `Future`.
8. [**structured concurrency**](08-structured-concurrency.md). `StructuredTaskScope` как **preview API** Java 27.

Уроки идут от простого к сложному. Уроки 7 и 8 связаны с самим проектом. После них можно возвращаться к файлу `TASKS.md`. Урок 4 готовит задание 4, урок 6 готовит задание 5, а уроки 7 и 8 готовят задания 6 и 7.

[↑ К оглавлению](#toc)

<a id="readme-gde-chto-lezhit"></a>
## Где что лежит

- Уроки лежат в папке `docs` в корне проекта.
- Заготовки заданий лежат в `src/main/java/ru/interview/loom/lessons`, по одной папке `lessonNN` на урок.
- Примеры к теории лежат в `src/test/java/ru/interview/loom/lessons/lessonNN/examples`.
- Тесты заданий лежат в `src/test/java/ru/interview/loom/lessons/lessonNN`. Они называются `LessonNNExerciseTest`.
- Помощники тестов `ConcurrencyMeter` и `CallProbe` лежат в `src/test/java/ru/interview/loom/lessons`.
- Программа `PinProbe` для урока 5 лежит в `src/test/resources/lessons/lesson05`.

[↑ К оглавлению](#toc)

<a id="readme-pochemu-zagotovki-lezhat-v-src-main"></a>
## Почему заготовки лежат в src/main

Тест задания вызывает заготовку так же, как обычный код проекта вызывает свои классы. Поэтому заготовка лежит в `src/main/java`, в отдельном пакете `ru.interview.loom.lessons`. Так задание остаётся рабочим кодом, а тесты остаются тестами.

Заготовка не ломает обычную сборку. Она компилируется, а ошибка `UnsupportedOperationException` появляется только при вызове метода. Приложение классы из пакета `lessons` не вызывает.

Когда курс закончится, пакет `lessons`, папку `docs` и два блока в `build.gradle` можно удалить целиком. Остальной проект от этого не изменится.

[↑ К оглавлению](#toc)

<a id="readme-kak-ustroeny-testy-zadaniy"></a>
## Как устроены тесты заданий

Каждый тест задания помечен аннотацией `@Tag("exercise")`. Обычная команда `test` такие тесты пропускает. Поэтому `gradlew.bat build` и `gradlew.bat test` остаются зелёными, пока вы решаете задания.

Для тестов заданий в `build.gradle` добавлены два блока.

- Первый блок настраивает задачу `test`. Он исключает тег `exercise`, если вы не назвали тест явно. Когда тест назван явно, например кнопкой Run в IntelliJ IDEA, тег не мешает. Без этого условия кнопка Run на тесте задания сообщала бы, что тестов не найдено.
- Второй блок добавляет задачу `exerciseTest`. Она запускает только тесты с тегом `exercise`.

Флаги `--enable-preview` и UTF-8 для `exerciseTest` берутся из общей настройки всех задач `Test`, которая в проекте уже была.

[↑ К оглавлению](#toc)

<a id="readme-komandy-dlya-windows"></a>
## Команды для Windows

Команды ниже запускаются в корне проекта, где лежит `build.gradle`. В командной строке `cmd` пишите `gradlew.bat`. В PowerShell пишите `.\gradlew.bat`.

| Что нужно | Команда |
|---|---|
| Все обычные тесты, включая примеры уроков | `gradlew.bat test` |
| Примеры одного урока | `gradlew.bat test --tests "ru.interview.loom.lessons.lesson01.examples.Lesson01ExamplesTest"` |
| Примеры всех уроков | `gradlew.bat test --tests "*ExamplesTest"` |
| Тесты заданий всех уроков | `gradlew.bat exerciseTest` |
| Тест задания одного урока | `gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson01.Lesson01ExerciseTest"` |
| Один тест задания | `gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson01.Lesson01ExerciseTest.virtualBuilderGivesVirtualThread"` |

Номер урока в именах меняйте на нужный. Команда `exerciseTest` без фильтра сейчас упадёт, пока решены не все задания. Это ожидаемо.

[↑ К оглавлению](#toc)

<a id="readme-intellij-idea"></a>
## IntelliJ IDEA

Откройте файл теста и нажмите зелёную кнопку рядом с названием класса или метода. Тест запустится через Gradle, потому что в настройках проекта выбрано Build and run using Gradle. Так работают и примеры, и тесты заданий.

Если нужны все тесты заданий, откройте окно Gradle и выполните задачу `verification | exerciseTest`.

Если IntelliJ IDEA 2024.3 подчёркивает красным `StructuredTaskScope` или `ScopedValue`, это подсказка редактора. Она не знает Java 27. Сборку делает Gradle на JDK 27, поэтому тесты запускаются без ошибок.

[↑ К оглавлению](#toc)

<a id="readme-versii"></a>
## Версии

- JDK 27. Это версия проекта, уроки проверены на Temurin 27.0.1.1.
- Gradle 9.9.3 из wrapper проекта.
- JUnit 5 и AssertJ приходят из `spring-boot-starter-webmvc-test`. Новые зависимости не нужны.
- Тесты уроков не поднимают Spring и не запускают приложение.

[↑ К оглавлению](#toc)

<a id="readme-resheniya"></a>
## Решения

Эталонных решений в проекте нет. Когда решите задание, пришлите класс на проверку.

[↑ К оглавлению](#toc)
