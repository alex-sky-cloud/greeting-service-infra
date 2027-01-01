# Шаг 1. BeanDefinition

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 1. Затем выполните практическое задание в этом файле.

На шаге 1 Spring ещё не создаёт прикладные Java-объекты. Он поднимает пустой **ApplicationContext** и кладёт в реестр рецепты будущих **bean**.

## Оглавление

- [Что происходит на шаге 1](#что-происходит-на-шаге-1)
- [Где искать строки в консоли](#где-искать-строки-в-консоли)
- [Как читать строку STARTUP](#как-читать-строку-startup)
- [Что сделано в приложении](#что-сделано-в-приложении)
- [Задание](#задание)
- [Что должно быть видно](#что-должно-быть-видно)

## Что происходит на шаге 1

Что такое **BeanDefinition**

  - Рецепт будущего **bean**: какой класс, какие зависимости. Самого Java-объекта ещё нет.

Кто хранит рецепты

  - Реестр **BeanDefinitionRegistry**. Его реализует `DefaultListableBeanFactory`. Это хранилище, не обработчик `BeanDefinitionRegistryPostProcessor` с шага 2.

Что Spring уже положил в реестр

  - Рецепт стартового класса с `@SpringBootApplication` и служебные рецепты Spring, среди них `ConfigurationClassPostProcessor`.

Чего ещё нет

  - Рецептов `AccountController`, `AccountServiceImpl` и репозиториев. Сканирования пакетов ещё не было. Объекта `AccountServiceImpl` в памяти нет.

Когда появится Java-объект

  - На шаге 4. Spring пометит этот момент именем `spring.beans.instantiate`.

## Где искать строки в консоли

Сначала запустите приложение обычным запуском. Команда и PostgreSQL — в [как запускать](README.md).

Смотрите **консоль**, не файл `.jfr` руками. Дождитесь заголовка:

```text

=== JFR: жизненный цикл бина ===
```

Кто печатает этот заголовок

  - Наш код, не Spring. После старта **bean** `ConcurrentAccountRequests` выгружает запись в `build/lifecycle.jfr`.

```java

recording.dump(recordingFile);
```

Затем вызывает печать.

```java

PrintLifecycleRecording.print(recordingFile);
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/demo/ConcurrentAccountRequests.java`.

Сразу под заголовком идут строки шагов запуска. На шаге 1 нужны три из них. В консоли каждая занимает отдельную строку:

```text

STARTUP  spring.context.refresh
STARTUP  spring.context.config-classes.parse
STARTUP  spring.context.beandef-registry.post-process
```

Если заголовок уже пролистали, тот же блок можно напечатать снова:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew printLifecycleJfr
```

## Как читать строку STARTUP

Каждая такая строка состоит из двух частей.

  - `Левая часть` — маркер печати, например `STARTUP`.

  - `Правая часть` — имя шага, которое записал Spring.

Кто пишет маркер `STARTUP`

  - Наш класс `PrintLifecycleRecording`. Spring это слово в событие JFR не кладёт.

Что такое правая часть, например `spring.context.refresh`

  - Это не свойство Spring Boot. В `application.yml` такого ключа нет. Запись `spring: context: refresh` к этой строке не относится.

Для чего Spring пишет это имя

  - Таким образом, Spring помечает отрезок времени, по которому можно следить за развитием жизненного цикла: 
    - например, сейчас идёт `refresh()` у **ApplicationContext**. Так в JFR видно, что контейнер начал собирать контекст.

Откуда набор таких свойств (имен) взялся:

  - Его зашил Spring Framework в класс `AbstractApplicationContext`. 
   - Например, когда вызывается `refresh()`, Spring пишет в JFR событие с полем -> `name = "spring.context.refresh"`. 
     - То есть, мы эту строку не задаём в нашем коде. Наш класс только печатает то, что **Spring** уже записал.

Что значат три правые части на шаге 1.

  - `spring.context.refresh` — Spring начал сборку **ApplicationContext**.

  - `spring.context.config-classes.parse` — Spring разбирает классы с `@Configuration`.

  - `spring.context.beandef-registry.post-process` — обработчики работают с реестром **BeanDefinition**. Прикладных Java-объектов ещё нет.

Ниже по консоли появятся другие строки с тем же маркером `STARTUP`. 
- Например, среди них увидим шаг создания объекта **bean**, в `stackTrace` это событие можно найти по ключу:

```text

STARTUP  spring.beans.instantiate
```

Что значит `spring.beans.instantiate` ?

  - Spring создаёт Java-объект **bean**.
    - Это шаг 4 (согласно конспекту), не шаг 1. 
    - Имя этого `ключа` тоже задал Spring.
  - На текущем шаге, пока этой строки нет для прикладного **bean**, так как конструктора `AccountServiceImpl` ещё не было.

Три строки шага 1 стоят выше строк `spring.beans.instantiate` и выше строк `[lifecycle] constructor`.

Как наш класс собирает строку в консоли (Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/PrintLifecycleRecording.java`.):

  - Берёт поле `name` события Spring и пишет его после маркера `STARTUP`.

```java

System.out.println("STARTUP  " + name + (tags.isEmpty() ? "" : "  " + tags));
```

## Что сделано в приложении

**JFR** сам не знает о Spring. 
 - Событие с именем `spring.context.refresh` появится, только если запись открыта `до сборки контекста` и к `SpringApplication` подключён `FlightRecorderApplicationStartup` (это класс из пакета `org.springframework.core.metrics.jfr`).

Кто что делает в `main`

Мы открываем запись JFR.

```java

Recording recording = LifecycleRecording.start(recordingFile);
```

Создаём `SpringApplication`.

```java

SpringApplication application = new SpringApplication(LifecycleJfrApplication.class);
```

Подключаем `FlightRecorderApplicationStartup`. Этот класс Spring переводит шаги контейнера в события JFR.

```java

application.setApplicationStartup(new FlightRecorderApplicationStartup());
```

Только после этого вызываем `run`. Дальше Spring сам пишет шаги в запись.

```java

application.run(args);
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/LifecycleJfrApplication.java`.

Почему запись открывают до `run`

  - Если открыть её после `refresh()`, Spring уже прошёл шаг 1 без записи. Тогда строк `STARTUP  spring.context.refresh` и `STARTUP  spring.beans.instantiate` в файле не будет.

Какое событие Spring мы включаем в записи

  - Тип `org.springframework.core.metrics.jfr.FlightRecorderStartupEvent`. 


- Из него потом печатают строки `STARTUP`.

```java

recording.enable("org.springframework.core.metrics.jfr.FlightRecorderStartupEvent")
        .withStackTrace();
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/LifecycleRecording.java`.

Подробнее этот порядок разобран в [пункте 2.1](../bean-lifecycle-jfr.md#21-шаги-applicationstartup) документа `bean-lifecycle-jfr.md`.

## Задание

Обычный запуск: [как запускать](README.md).

1. Запустите приложение обычным `./gradlew bootRun`.
2. В консоли найдите заголовок `=== JFR: жизненный цикл бина ===`.
3. Под ним найдите три строки `STARTUP` шага 1, каждую на своей строке.
4. Ниже найдите первую строку `STARTUP  spring.beans.instantiate` и убедитесь, что она стоит после трёх строк шага 1.

## Что должно быть видно

Что идёт сначала

  - `spring.context.refresh` и разбор классов с `@Configuration`.

Что идёт позже

  - Создание Java-объекта **bean**: `spring.beans.instantiate`. Это шаг 4.

Чего нет на шаге 1

  - Строк `[lifecycle] constructor` для прикладных **bean**. Объектов в памяти ещё нет.
