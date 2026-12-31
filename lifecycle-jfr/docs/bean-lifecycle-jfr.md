# Жизненный цикл bean в Spring Boot: трассировка через JFR

Документ описывает проект `lifecycle-jfr`. Проект показывает на живом запуске Spring Boot, в каком порядке контейнер создаёт **bean**, вызывает **callbacks** (обратные вызовы контейнера), пропускает каждый **bean** через `BeanPostProcessor` и оборачивает часть из них в **proxy**.

Главный акцент документа — две фазы `BeanPostProcessor`:

- `postProcessBeforeInitialization` — обработка **bean** до методов инициализации;
- `postProcessAfterInitialization` — обработка **bean** после методов инициализации, где работает **auto-proxy** (автоматическое создание proxy).

Запись событий ведёт JDK Flight Recorder (JFR). В консоль попадают только шаги нужных **bean**, а не вся JVM.

Стек не реактивный: Java 27, Spring Boot 4, Spring MVC, Flyway, PostgreSQL. Данные читаются двумя способами:

- счета — через `JdbcTemplate`: SQL пишет разработчик;
- платежи — через Spring Data JPA: реализацию репозитория создаёт Spring.

После старта три клиента в виртуальных потоках читают свой счёт и его платежи через HTTP.

К каждой фазе дан пример из рабочего проекта Spring Boot. На собеседовании обычно просят именно такой пример: «что в реальном проекте происходит на этой фазе».

---

## Оглавление

- [1. Зачем нужен проект](#1-зачем-нужен-проект)
    - [1.1. Что такое advisor](#11-что-такое-advisor)
- [2. Что JFR записывает сам и чего не записывает](#2-что-jfr-записывает-сам-и-чего-не-записывает)
    - [2.1. Шаги `ApplicationStartup`](#21-шаги-applicationstartup)
    - [2.2. Что лежит в объекте `FlightRecorderStartupEvent`](#22-что-лежит-в-объекте-flightrecorderstartupevent)
    - [2.3. Какие шаги `ApplicationStartup` не показывает](#23-какие-шаги-applicationstartup-не-показывает)
    - [2.4. Как проект дополняет запись](#24-как-проект-дополняет-запись)
    - [2.5. Callback и событие `BeanStep`](#25-callback-и-событие-beanstep)
    - [2.6. Pinning виртуального потока](#26-pinning-виртуального-потока)
    - [2.7. Полное имя своего события в `enable()`](#27-полное-имя-своего-события-в-enable)
    - [2.8. Событие `SocketRead`](#28-событие-socketread)
    - [2.9. Событие `SocketWrite`](#29-событие-socketwrite)
    - [2.10. Событие `TLSHandshake`](#210-событие-tlshandshake)
    - [2.11. Установка соединения](#211-установка-соединения)
- [3. Как устроен проект](#3-как-устроен-проект)
    - [3.1. Каталоги](#31-каталоги)
    - [3.2. Слои и пакеты](#32-слои-и-пакеты)
    - [3.3. Какие bean наблюдаем](#33-какие-bean-наблюдаем)
    - [3.4. Два endpoint и три клиента](#34-два-endpoint-и-три-клиента)
- [4. `JdbcTemplate` и Spring Data: как Spring создаёт репозиторий](#4-jdbctemplate-и-spring-data-как-spring-создаёт-репозиторий)
    - [4.1. `JdbcAccountRepository`: класс пишет разработчик](#41-jdbcaccountrepository-класс-пишет-разработчик)
    - [4.2. `PaymentRepository`: класс создаёт Spring Data](#42-paymentrepository-класс-создаёт-spring-data)
    - [4.3. Сравнение](#43-сравнение)
- [5. Как Spring Boot создаёт `DataSource`](#5-как-spring-boot-создаёт-datasource)
- [6. `BeanPostProcessor`: фазы before и after](#6-beanpostprocessor-фазы-before-и-after)
    - [6.1. Через `BeanPostProcessor` проходит каждый bean](#61-через-beanpostprocessor-проходит-каждый-bean)
    - [6.2. Порядок `BeanPostProcessor` в проекте](#62-порядок-beanpostprocessor-в-проекте)
    - [6.3. `postProcessBeforeInitialization`](#63-postprocessbeforeinitialization)
    - [6.4. Инициализация между before и after](#64-инициализация-между-before-и-after)
    - [6.5. `postProcessAfterInitialization` и auto-proxy](#65-postprocessafterinitialization-и-auto-proxy)
    - [6.6. Что получили bean проекта](#66-что-получили-bean-проекта)
- [7. Жизненный цикл `accountServiceImpl` по шагам](#7-жизненный-цикл-accountserviceimpl-по-шагам)
- [8. Примеры из рабочего проекта по фазам](#8-примеры-из-рабочего-проекта-по-фазам)
- [9. Транзакция на запросе](#9-транзакция-на-запросе)
- [10. Виртуальные потоки трёх клиентов](#10-виртуальные-потоки-трёх-клиентов)
- [11. Как запускать](#11-как-запускать)
    - [11.1. PostgreSQL](#111-postgresql)
    - [11.2. Приложение](#112-приложение)
    - [11.3. Повторно напечатать запись](#113-повторно-напечатать-запись)
- [12. Как смотреть самому](#12-как-смотреть-самому)
    - [12.1. Консоль: `[lifecycle]`, `[bpp]`, `[proxy]`, SQL](#121-консоль-lifecycle-bpp-proxy-sql)
    - [12.2. Файл `.jfr` и фильтр](#122-файл-jfr-и-фильтр)
    - [12.3. Java Mission Control](#123-java-mission-control)
- [13. Практические задания по шагам](#13-практические-задания-по-шагам)

---

## 1. Зачем нужен проект

Схема жизненного цикла из учебника не показывает, какие классы Spring реально участвуют в каждой фазе. Проект нужен, чтобы увидеть этот порядок на живом старте и на HTTP-запросе.

На старте контейнер выполняет такие действия:

1. Контейнер разбирает классы `@Configuration` и регистрирует `BeanDefinition`. Spring Data на этом же этапе находит интерфейс `PaymentRepository` и регистрирует для него `BeanDefinition` с классом `JpaRepositoryFactoryBean`.
2. Автоконфигурация Spring Boot создаёт `DataSource` типа `HikariDataSource`.
3. Flyway выполняет миграции базы данных.
4. Hibernate поднимает `EntityManagerFactory` и сверяет сущность `Payment` с таблицей `payments`.
5. Контейнер создаёт `AccountServiceImpl`: вызывает конструктор, **callbacks** интерфейсов `Aware`, метод с `@PostConstruct`, `afterPropertiesSet()` и в конце оборачивает объект в транзакционный **proxy**.
6. Контейнер передаёт контроллерам **proxy** сервисов, а не исходные объекты.

На запросе три виртуальных потока одновременно вызывают `GET /accounts/{id}` и `GET /accounts/{id}/payments`. Каждый запрос проходит через `@Transactional`, читает PostgreSQL и завершается `commit`.

![Рис. 1. Связь запуска Spring Boot, записи JFR, БД PostgreSQL и виртуальных потоков](images/01-project-overview.png)

### 1.1. Что такое advisor

<span style="color:#1A56C4;font-weight:700">Advisor</span> — правило на <span style="color:#1A56C4;font-weight:700">proxy</span>: какие методы перехватывать и что сделать вокруг вызова.

У правила две части.

<span style="color:#1A56C4;font-weight:700">Pointcut</span> — какие методы подходят. Например, методы с `@Transactional`.

<span style="color:#1A56C4;font-weight:700">Advice</span> — что сделать, когда такой метод вызвали. Для транзакции это `TransactionInterceptor`: открыть транзакцию, вызвать метод сервиса, затем `commit` или `rollback`.

Поэтому у <span style="color:#1A56C4;font-weight:700">proxy</span> `AccountServiceImpl` в списке <span style="color:#1A56C4;font-weight:700">advisors</span> виден `TransactionInterceptor`. Контроллер вызывает `findById()`, сначала срабатывает это правило, потом уже код сервиса.

Как <span style="color:#1A56C4;font-weight:700">advisor</span> попадает на <span style="color:#1A56C4;font-weight:700">bean</span> в фазе `postProcessAfterInitialization` — пункт 6.5.

---

## 2. Что JFR записывает сам и чего не записывает

### 2.1. Шаги `ApplicationStartup`

JFR сам не знает о Spring. Spring пишет в запись JFR свои шаги запуска, если в `main` подключить `FlightRecorderApplicationStartup`.

- Источник: https://docs.spring.io/spring-framework/reference/core/beans/context-introduction.html

> The default ApplicationStartup implementation is a no-op variant, for minimal overhead. This means no metrics will be collected during application startup by default. Spring Framework ships with an implementation for tracking startup steps with Java Flight Recorder: FlightRecorderApplicationStartup.

**Перевод:**

> Реализация `ApplicationStartup` по умолчанию ничего не делает, чтобы не добавлять накладных расходов. Поэтому по умолчанию при старте приложения метрики не собираются. Spring Framework поставляет реализацию, которая записывает шаги запуска через Java Flight Recorder: `FlightRecorderApplicationStartup`.

```java

// Если запись открыть после refresh(), шаги instantiate уже не попадут в файл.
// Поэтому запись открывают до SpringApplication.run.
Recording recording = LifecycleRecording.start(recordingFile);

// Контекст ещё не создан, шаги контейнера ещё не пишутся.
// new SpringApplication только готовит объект запуска.
SpringApplication application = new SpringApplication(LifecycleJfrApplication.class);

// По умолчанию ApplicationStartup ничего не пишет в JFR.
// FlightRecorderApplicationStartup кладёт шаги контейнера в FlightRecorderStartupEvent.
application.setApplicationStartup(new FlightRecorderApplicationStartup());

// run поднимает ApplicationContext и внутри вызывает refresh.
// Шаги ApplicationStartup пишутся в JFR именно во время этого вызова.
application.run(args);
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/LifecycleJfrApplication.java`.

Сама запись включает событие Spring, из которого потом печатают строки `STARTUP`:

```java

recording.enable("org.springframework.core.metrics.jfr.FlightRecorderStartupEvent")
        .withStackTrace();
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/LifecycleRecording.java`.

После старта **bean** `ConcurrentAccountRequests` выгружает `build/lifecycle.jfr` и печатает блок `=== JFR: жизненный цикл бина ===`.

```java

recording.dump(recordingFile);
PrintLifecycleRecording.print(recordingFile);
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/demo/ConcurrentAccountRequests.java`.

Печать берёт поле `name` события и пишет его в консоль с префиксом `STARTUP`:

```java

System.out.println("STARTUP  " + name + (tags.isEmpty() ? "" : "  " + tags));
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/PrintLifecycleRecording.java`.

Шаг `spring.beans.instantiate` отмечает создание **bean** и его зависимостей.

- Источник: https://docs.spring.io/spring-framework/reference/core/appendix/application-startup-steps.html

> `spring.beans.instantiate` — Instantiation of a bean and its dependencies. Tags: `beanName` the name of the bean, `beanType` the type required at the injection point.

**Перевод:**

> `spring.beans.instantiate` — создание bean и его зависимостей. Теги: `beanName` — имя bean, `beanType` — тип, который запрошен в точке внедрения.

В JFR эти шаги записаны как события `org.springframework.core.metrics.jfr.FlightRecorderStartupEvent` в категории **Spring Application**. Что лежит внутри объекта и что делает метод `withStackTrace()` — в пункте 2.2.

![Рис. 2.1. Как ApplicationStartup и FlightRecorderApplicationStartup записывают шаги контейнера в JFR](images/02-1-application-startup-steps.png)

### 2.2. Что лежит в объекте `FlightRecorderStartupEvent`

**FlightRecorderStartupEvent** — класс, который хранит одно событие запуска в конкретный момент. Объект создаёт `FlightRecorderApplicationStartup`. Потом его читает Java Flight Recorder.

Метод `Recording.enable()` включает запись объектов этого класса. Без этого вызова такие объекты в файл не попадут. Метод `withStackTrace()` включает трассировку стека для этого события.

Когда Spring входит в метод `AbstractApplicationContext.refresh()`, он вызывает `applicationStartup.start("spring.context.refresh")`. `FlightRecorderApplicationStartup` создаёт объект и заполняет поля:

```text

eventId  = 1
parentId = 0
name     = spring.context.refresh
tags     = (пока пусто)
```

`eventId` — номер этого шага. `parentId` — номер шага снаружи. `name` — строка, которую Spring сам передал в метод `start()`. Это метка шага, не имя нашего класса.

Затем вызывается метод `begin()`. С этого момента JFR засекает длительность.

Метод `withStackTrace()` говорит JFR: к этому событию приложи ещё снимок вызовов в потоке. Без `withStackTrace()` в объекте будут только `eventId`, `parentId`, `name` и `tags`. Со `withStackTrace()` рядом лежит список методов, которые тогда были на стеке. Это не `name` и не `tags`. Это как список методов в исключении: кто кого вызвал.

Результат для шага `spring.context.refresh` выглядит так:

```text

eventId  = 1
parentId = 0
name     = spring.context.refresh
tags     =
стек:
  AbstractApplicationContext.refresh
  ServletWebServerApplicationContext.refresh
  SpringApplication.refresh
```

Внизу стека — метод, который вызвал `start()`. Обычно это метод `AbstractApplicationContext.refresh()`.

Внутри `refresh` Spring открывает вложенный шаг и снова вызывает `start("spring.beans.instantiate")`. У нового объекта родитель — шаг `1`:

```text

eventId  = 2
parentId = 1
name     = spring.beans.instantiate
tags     = beanName=accountServiceImpl,beanType=...
стек:
  AbstractAutowireCapableBeanFactory.createBean
  AbstractBeanFactory.doGetBean
  AbstractApplicationContext.refresh
```

`name` ставит Spring. `tags` тоже ставит Spring, через метод `tag()`. Для шага `spring.beans.instantiate` он кладёт имя **bean** и тип. `accountServiceImpl` — пример из этого проекта: в этот момент создаётся именно этот **bean**. Для `dataSource` в `tags` будет другое имя.

Стек у этого события другой: наверху методы создания **bean**, ниже тот же `refresh`.

Когда шаг заканчивается, вызывается метод `end()`, в `tags` дописывают пары ключ=значение, затем метод `commit()`. Готовый объект вместе со стеком читает Java Flight Recorder и кладёт его в файл `.jfr`.

![Рис. 2.2. Структура объекта FlightRecorderStartupEvent и передача тегов в запись JFR](images/02-2-flight-recorder-startup-event.png)

### 2.3. Какие шаги `ApplicationStartup` не показывает

`ApplicationStartup` записывает фазы контейнера: `refresh`, разбор конфигурационных классов и `instantiate`.

Spring сам не ставит отдельные шаги на **callbacks** жизненного цикла. Без своего вызова `start` в записи нет таких строк:

- вызов метода с `@PostConstruct`;
- вызов `InitializingBean.afterPropertiesSet()`;
- вызов `postProcessBeforeInitialization` и `postProcessAfterInitialization`;
- момент, когда **bean** становится **proxy**;
- вход в метод с `@Transactional` и `commit`.

Вызов `@PostConstruct` происходит внутри шага `instantiate` того же **bean**. Транзакция на HTTP-запросе к запуску контекста не относится.

Это не запрет увидеть **callback** в том же `FlightRecorderStartupEvent`. Метод `applicationStartup.start("имя")` открывает свой шаг. `FlightRecorderApplicationStartup` кладёт его в ту же запись, что и `spring.context.refresh`. Имя задаёте вы. Префикса `spring.*` у такого шага нет.

В проекте так записан `@PostConstruct` сервиса счетов. Объект `ApplicationStartup` сервис получает в `setApplicationStartup`. Затем метод `warmAccountTable` открывает шаг `demo.account-service.post-construct`.

```java

StartupStep step = applicationStartup.start("demo.account-service.post-construct");
step.tag("beanName", beanName);
try {
    long rows = accounts.findById(1).isPresent() ? 1 : 0;
    BeanSteps.commit(beanName, getClass(), "postConstruct", "seedRowsChecked=" + rows);
} finally {
    step.end();
}
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/service/impl/AccountServiceImpl.java`.

Печать оставляет имена с префиксом `demo.`:

```java

if (name.startsWith("demo.")) {
    return true;
}
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/PrintLifecycleRecording.java`.

В консоли это строка:

```text

STARTUP  demo.account-service.post-construct  beanName=accountServiceImpl
```

Тот же вызов `start` можно поставить в `afterPropertiesSet` или в `BeanPostProcessor`. Тогда эти шаги тоже появятся как `STARTUP`. Остальные **callbacks** в этом проекте записаны событиями `BeanStep` и `TransactionStep`. Таблица типов — раздел 2.4. Что такое **callback** и как его включает метод `enable()` — пункт 2.5.

![Рис. 2.3. Что фиксирует и чего не фиксирует ApplicationStartup в жизненном цикле bean](images/02-3-missing-startup-steps.png)

### 2.4. Как проект дополняет запись

Проект добавляет собственные события JFR и включает только нужные типы событий:

| Событие | Кто пишет | Что показывает |
|---|---|---|
| `FlightRecorderStartupEvent` | Spring и `AccountServiceImpl` | `refresh`, `instantiate`, разбор `@Configuration`, свой шаг `demo.account-service.post-construct` |
| `com.example.lifecycle.jfr.BeanStep` | `BeanSteps` и `LifecycleTraceProcessor` | конструктор, `Aware`, BPP before и after, `@PostConstruct`, **proxy**, destroy |
| `com.example.lifecycle.jfr.TransactionStep` | сервисы `service.impl` и `TransactionJfrSynchronization` | вход в метод, `beforeCommit`, `afterCommit` |
| `jdk.VirtualThreadStart` | JVM | потоки `user-1` … `user-3` |
| `jdk.VirtualThreadPinned` | JVM | виртуальный поток ждал и не смог отцепиться от **carrier**; пункт 2.6 |
| `jdk.SocketRead` | JVM | чтение с TCP-сокета, ожидание ответа PostgreSQL; пункт 2.8 |

`LifecycleTraceProcessor` — собственный `BeanPostProcessor` проекта. Spring вызывает его для каждого **bean**, но он пишет событие только для инфраструктуры (`DataSource`, Flyway, `JdbcTemplate`, `entityManagerFactory`, `transactionManager`) и для **bean** слоёв `web`, `service`, `repository`. Остальные сотни **bean** Spring Boot он пропускает без записи.

Шаблон `src/main/resources/jfr/lifecycle.jfc` описывает тот же узкий набор событий. Он нужен, если запись включают флагом `-XX:StartFlightRecording:settings=…`, а не из `main`.

- Источник: https://docs.oracle.com/en/java/javase/26/jfapi/flight-recorder-configurations.html

> Specify which configuration to use with the settings command-line option when starting a recording.

**Перевод:**

> Какую конфигурацию использовать, задают параметром командной строки `settings` при старте записи.

![Рис. 2.4. Источники событий в файле lifecycle.jfr](images/02-4-custom-jfr-events.png)

### 2.5. Callback и событие `BeanStep`

**Callback** — метод вашего объекта, который вызывает Spring в нужный момент жизненного цикла. Вы этот метод у контейнера сами не вызываете.

```java

@PostConstruct
void warmAccountTable() {
```

Spring создал объект `AccountServiceImpl`. Затем Spring сам вызывает метод `warmAccountTable()`, потому что на нём стоит `@PostConstruct`. Этот вызов и есть **callback**.

```java

BeanSteps.commit(beanName, getClass(), "postConstruct", "seedRowsChecked=" + rows);
```

Пользовательский класс `BeanSteps` в этот момент создаёт объект `BeanStepEvent` и вызывает метод `commit()`. Контейнер события сам в файл ничего не кладёт.

```java

recording.enable("com.example.lifecycle.jfr.BeanStep")
        .withStackTrace();
```

Метод `Recording.enable()` включает запись объектов класса `BeanStepEvent`. Без этого вызова объект создастся, а в файл `.jfr` не попадёт.

Метод `withStackTrace()` включает трассировку стека для этого события. К объекту прилагается список методов Java, которые выполнялись, когда объект создали. Результат в записи выглядит так:

```text

BEAN  postConstruct  accountServiceImpl  AccountServiceImpl
         CommonAnnotationBeanPostProcessor.postProcessBeforeInitialization
         AbstractAutowireCapableBeanFactory.initializeBean
```

Наверху стека — метод Spring, который вызвал ваш **callback**. Ниже — методы, из которых этот вызов пришёл.

Тот же приём у события `TransactionStep`: метод `enable()` включает запись объектов класса `TransactionStepEvent`, метод `withStackTrace()` кладёт стек вызова метода с `@Transactional`.

Полный класс записи: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/LifecycleRecording.java`.

Полный класс **callback** сервиса: `lifecycle-jfr/src/main/java/com/example/lifecycle/service/impl/AccountServiceImpl.java`.

Как выглядит строка в `enable()` и какие методы из вашего класса из-за этого попадают в файл — пункт 2.7. Как увидеть **pinning** тех же виртуальных потоков — пункт 2.6.

![Рис. 2.5. Связь callbacks BeanPostProcessor и LifecycleTraceProcessor с событием BeanStep](images/02-5-callback-and-bean-step.png)

### 2.6. Pinning виртуального потока

Клиенты `ConcurrentAccountRequests` работают в виртуальных потоках `user-N`. Обычно виртуальный поток, когда ждёт сеть, отцепляется от **carrier**. Тогда **carrier** может взять другой виртуальный поток.

**Pinning** — другая ситуация. Виртуальный поток ждёт, но отцепиться от **carrier** не может. **Carrier** остаётся занят этим потоком.

JVM в этот момент создаёт объект события `jdk.VirtualThreadPinned`. Этот объект потом читает Java Flight Recorder.

Запись `new Recording()` создаётся без настроек. Поэтому этот тип нужно включить явно.

```java

recording.enable("jdk.VirtualThreadPinned")
        .withThreshold(Duration.ofMillis(1))
        .withStackTrace();
```

Метод `Recording.enable()` включает запись объектов `jdk.VirtualThreadPinned`. Без этого вызова такие объекты в файл не попадут.

Метод `withThreshold()` задаёт порог. В файл попадёт только **pinning** дольше 1 мс. Короче 1 мс JVM объект всё равно может создать, JFR его не запишет.

Метод `withStackTrace()` включает трассировку стека для этого события. Трассировка стека — список методов, которые выполнялись, когда объект события создали. По этому списку видно, на каком вызове поток держал **carrier**.

Объекты попадают в файл `.jfr`. Консоль `PrintLifecycleRecording` печатает старт потоков `user-N`, а не **pinning**. Pinning смотрят в Java Mission Control или командой:

```bash

jfr print --events jdk.VirtualThreadPinned lifecycle-jfr/build/lifecycle.jfr
```

Полный класс записи: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/LifecycleRecording.java`.

![Рис. 2.6. Поведение виртуального потока при обычном ожидании и при pinning на carrier-потоке](images/02-6-virtual-thread-pinning.png)

### 2.7. Полное имя своего события в `enable()`

Чтобы **callbacks** вашего класса попали в файл `.jfr` вместе со стеком, в записи включают ваш тип события. В метод `Recording.enable()` передают не класс сервиса и не пакет целиком. Передают значение аннотации `@Name` у вашего класса-события. Это полная строка: пакет и короткое имя.

Класс-событие в проекте выглядит так:

```java

@Name("com.example.lifecycle.jfr.BeanStep")
public class BeanStepEvent extends Event {
```

Включение записи копирует ту же строку:

```java

recording.enable("com.example.lifecycle.jfr.BeanStep")
        .withStackTrace();
recording.enable("com.example.lifecycle.jfr.TransactionStep")
        .withStackTrace();
```

Строка `com.example.lifecycle.jfr.BeanStep` совпадает с `@Name`. Класс Java при этом называется `BeanStepEvent`. Если передать в `enable()` имя `AccountServiceImpl` или имя `BeanStepEvent`, JFR будет искать другой тип события и ваши объекты в файл не запишет.

Метод `withStackTrace()` включает трассировку стека для этого типа. Тогда у каждого события в файле лежит список методов, которые выполнялись, когда объект создали.

В файл попадает не каждый метод класса подряд. Попадает каждый **callback**, из которого вызвали `BeanSteps.commit()` или запись `TransactionStep`. Модификатор метода для JFR не важен: подойдёт и `public`, и `private`. Аннотация сама файл не заполняет.

Метод с `@PostConstruct` попадёт, если из него вызвали `BeanSteps.commit()`. Метод с `@Transactional` попадёт в событие `TransactionStep`, если его записали пользовательские классы `TransactionSteps` и `TransactionJfrSynchronization`. Конструктор и обычный метод — тот же приём: нужен вызов `commit` из этого метода.

Пример из сервиса счетов. Метод `warmAccountTable()` — **callback** с `@PostConstruct`. Из него вызывают `BeanSteps.commit()`. После `enable("com.example.lifecycle.jfr.BeanStep").withStackTrace()` этот вызов лежит в файле вместе со стеком.

Полный класс события: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/BeanStepEvent.java`.

Полный класс записи: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/LifecycleRecording.java`.

Как положить в тот же файл чтение и запись TCP-сокета — пункты 2.8 и 2.9.

![Рис. 2.7. Связь аннотации @Name, метода Recording.enable() и утилиты jfr print](images/02-7-event-full-name-enable.png)

### 2.8. Событие `SocketRead`

Если в файл `.jfr` нужно положить ожидание ответа на TCP-сокете, включают тип `jdk.SocketRead`. В этом проекте это уже сделано в пользовательском классе `LifecycleRecording`.

```java

recording.enable("jdk.SocketRead")
        .withThreshold(Duration.ofMillis(1));
```

Метод `Recording.enable()` включает запись объектов `jdk.SocketRead`. Без этого вызова такие объекты в файл не попадут.

Событие инициирует JVM: поток читает байты с TCP-сокета. Этот объект потом читает Java Flight Recorder.

Это позволяет увидеть, сколько поток ждал ответ PostgreSQL. Клиенты `ConcurrentAccountRequests` читают счёт через JDBC и платежи через JPA. Тот же тип JVM создаёт, когда HTTP-клиент читает ответ Tomcat.

Метод `withThreshold()` задаёт порог: в файл попадёт только чтение дольше 1 мс.

![Рис. 2.8. Событие jdk.SocketRead при чтении ответа от PostgreSQL и HTTP-сервера](images/02-8-socket-read.png)

### 2.9. Событие `SocketWrite`

Если в файл `.jfr` нужно положить отправку байт на TCP-сокет, включают тип `jdk.SocketWrite`. В этом проекте этот тип пока не включён.

```java

recording.enable("jdk.SocketWrite")
        .withThreshold(Duration.ofMillis(1));
```

Метод `Recording.enable()` включает запись объектов `jdk.SocketWrite`. Без этого вызова такие объекты в файл не попадут.

Событие инициирует JVM: поток пишет байты в TCP-сокет. Этот объект потом читает Java Flight Recorder.

Это позволяет увидеть отправку SQL на PostgreSQL, не ожидание ответа. Пара к `jdk.SocketRead`: запись — запрос, чтение — ответ.

Метод `withThreshold()` задаёт порог: в файл попадёт только запись дольше 1 мс.

![Рис. 2.9. Событие jdk.SocketWrite при отправке SQL-запросов и HTTP-ответов](images/02-9-socket-write.png)

### 2.10. Событие `TLSHandshake`

Если соединение к базе или к HTTP идёт по TLS, и в файл `.jfr` нужно положить рукопожатие, включают тип `jdk.TLSHandshake`.

```java

recording.enable("jdk.TLSHandshake");
```

Метод `Recording.enable()` включает запись объектов `jdk.TLSHandshake`. Без этого вызова такие объекты в файл не попадут.

Событие инициирует JVM после успешного TLS-рукопожатия. Этот объект потом читает Java Flight Recorder.

Это позволяет увидеть, к какому узлу прошло рукопожатие и какой протокол выбрали. В этом проекте JDBC к PostgreSQL обычно без TLS, поэтому в пользовательском классе `LifecycleRecording` этот тип не включают.

![Рис. 2.10. Событие jdk.TLSHandshake при установке защищённого TLS-соединения](images/02-10-tls-handshake.png)

### 2.11. Установка соединения

Отдельного события JFR на `connect` в JDK 27 нет. Строку `jdk.SocketConnect` в `enable()` добавить нельзя: такого типа JVM не создаёт.

Это позволяет увидеть только уже установленный канал: отправку через `jdk.SocketWrite` и ожидание ответа через `jdk.SocketRead`.

![Рис. 2.11. TCP-подключение jdk.SocketConnect и отличие от переиспользования в connection pool](images/02-11-socket-connect.png)

---

## 3. Как устроен проект

### 3.1. Каталоги

`lifecycle-jfr` — отдельный Gradle-проект в корне репозитория, рядом с `profiling-study` и `reactive-study`.

| Путь | Назначение |
|---|---|
| `src/main/java/com/example/lifecycle` | код приложения, пакеты по слоям (раздел 3.2) |
| `src/main/resources/application.yml` | настройки; у каждого свойства комментарий, зачем оно нужно |
| `src/main/resources/db/migration` | миграции Flyway: `V0`–`V2` — схема и счета, `V3`–`V4` — платежи |
| `src/main/resources/docker-lifecycle-jfr` | PostgreSQL 16.4 в Docker, порт **5436** |
| `src/main/resources/jfr/lifecycle.jfc` | узкий шаблон JFR |
| `docs/bean-lifecycle-jfr.md` | этот документ |
| `build/lifecycle.jfr` | файл записи после старта |

Порт 5436 выбран так, чтобы не пересекаться с `docker-greeting` (5432), `docker-reactive-study` (5434) и `docker-reactor-workshop` (5435).

![Рис. 3.1. Структура каталогов проекта и их связи](images/03-1-project-directories.png)

### 3.2. Слои и пакеты

Код разложен по слоям. Каждый слой зависит только от слоя ниже и только через интерфейс.

| Пакет | Что лежит | Пример |
|---|---|---|
| `web` | REST-контроллеры: принимают HTTP и отдают DTO | `AccountController`, `PaymentController` |
| `service` | интерфейсы бизнес-операций | `AccountService`, `PaymentService` |
| `service.impl` | реализации с `@Service` и `@Transactional` | `AccountServiceImpl`, `PaymentServiceImpl` |
| `repository` | интерфейсы доступа к данным | `AccountRepository`, `PaymentRepository` |
| `repository.jdbc` | реализация на `JdbcTemplate` | `JdbcAccountRepository` |
| `domain.model` | данные, которые читает `JdbcTemplate` | `Account` (**record**) |
| `domain.entity` | сущности JPA | `Payment`, `PaymentStatus` |
| `domain.dto` | ответы REST | `AccountResponse`, `PaymentResponse`, `AccountPaymentsResponse` |
| `config` | собственная конфигурация | `DataSourceProbeConfig` |
| `jfr`, `demo` | трассировка и демонстрация | `LifecycleTraceProcessor`, `ConcurrentAccountRequests` |

**Почему `Account` — record, а `Payment` — класс.** `Account` читает `JdbcTemplate`: `RowMapper` вызывает конструктор record. Hibernate с `Account` не работает, поэтому record подходит.

`Payment` — сущность JPA, и record для неё не подходит. Спецификация Jakarta Persistence требует, чтобы класс сущности не был `final` и имел конструктор без аргументов. Record всегда `final`, и единственный его конструктор принимает все компоненты. Поэтому у `Payment` обычный класс с конструктором `protected Payment()`.

**Почему DTO отдельно от сущности.** В `application.yml` выключен `spring.jpa.open-in-view`. Поэтому соединение с базой закрывается вместе с транзакцией сервиса. Сервис переводит `Payment` в `PaymentResponse` внутри транзакции, а контроллер отдаёт наружу только DTO.

**Почему контроллер зависит от интерфейса.** `AccountController` получает `AccountService`, а не `AccountServiceImpl`. Spring подставляет туда **proxy** `AccountServiceImpl$$SpringCGLIB$$0`. Контроллеру не важно, какой это класс и есть ли у него **proxy**. В тесте контроллера вместо сервиса подставляют заглушку.

![Рис. 3.2. Слои и пакеты приложения lifecycle-jfr](images/03-2-layers-packages.png)

### 3.3. Какие bean наблюдаем

Цепочка зависимостей на старте:

1. `DataSourceConfiguration$Hikari` из автоконфигурации создаёт **bean** `dataSource` типа `HikariDataSource`.
2. `FlywayAutoConfiguration` получает этот `DataSource` и выполняет миграции `V0`…`V4`.
3. `HibernateJpaConfiguration` создаёт **bean** `entityManagerFactory`. Hibernate проверяет, что таблица `payments` совпадает с сущностью `Payment` (`ddl-auto: validate`).
4. **Bean** `jdbcTemplate` получает тот же `DataSource`.
5. `jdbcAccountRepository` получает `JdbcTemplate` и становится **proxy** из-за `@Repository`.
6. `accountServiceImpl` получает `AccountRepository`, проходит **callbacks** и становится CGLIB-**proxy** из-за `@Transactional`.
7. `paymentRepository` создаёт `JpaRepositoryFactoryBean`: получается JDK-**proxy** над `SimpleJpaRepository`.
8. `paymentServiceImpl` получает `PaymentRepository` и становится CGLIB-**proxy** из-за `@Transactional`.
9. `accountController` и `paymentController` получают **proxy** сервисов.
10. `JpaTransactionManager` регистрируется как **bean** `transactionManager`. Он управляет транзакциями и JPA, и `JdbcTemplate`: оба работают через одно соединение транзакции.

`DataSourceProbeConfig` сам пул соединений не создаёт. Его конструктор принимает готовый `DataSource`. Так видно, что `DataSource` пришёл из автоконфигурации, а не из собственного метода `@Bean`.

![Рис. 3.3. Наблюдаемые bean проекта по слоям](images/03-3-observed-beans.png)

### 3.4. Два endpoint и три клиента

Проект открывает два endpoint:

| Endpoint | Контроллер | Чем читает базу |
|---|---|---|
| `GET /accounts/{id}` | `AccountController` | `JdbcTemplate` в `JdbcAccountRepository` |
| `GET /accounts/{id}/payments` | `PaymentController` | Spring Data JPA в `PaymentRepository` |

После строки `Started LifecycleJfrApplication` Spring Boot вызывает один `ApplicationRunner` — `ConcurrentAccountRequests`.

Отчёты в консоль этот класс не перечисляет сам. В конструктор контейнер передаёт `List<StartupReport>`: все **bean**, которые реализуют интерфейс. Какой ключ у реализации, говорит метод `getKey()`: константа enum `StartupReportKey`, не имя **bean**. Порядок печати читается из `application.yml` в список `lifecycle.startup.reports`. Spring превращает строки yaml в тот же enum. Это видно в консоли: строки `[startup] собран` и `[startup] yaml`.

Новый отчёт: константа в `StartupReportKey`, строка в yaml и новый класс. `ConcurrentAccountRequests` не меняют.

Источник: https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired.html

**Цитата:**

> You can also instruct Spring to provide all beans of a particular type from the `ApplicationContext` by adding the `@Autowired` annotation to a field or method that expects an array of that type
>
> The same applies for typed collections

**Перевод:**

> Spring можно попросить отдать все bean нужного типа из `ApplicationContext`: для этого `@Autowired` ставят на поле или метод, который ждёт массив этого типа.
>
> То же самое действует для типизированных коллекций.

Затем класс создаёт `Executors.newThreadPerTaskExecutor` на фабрике виртуальных потоков с именами `user-1`, `user-2`, `user-3`. Каждый поток запрашивает свой счёт, затем платежи этого счёта. После ответов запись выгружается в `build/lifecycle.jfr` и печатается в консоль.

После этого приложение продолжает слушать порт 8086.

Виртуальные потоки для Tomcat включает свойство `spring.threads.virtual.enabled`.

- Источник: https://docs.spring.io/spring-boot/reference/features/spring-application.html

> To enable virtual threads, set the `spring.threads.virtual.enabled` property to `true`.

**Перевод:**

> Чтобы включить виртуальные потоки, задайте свойству `spring.threads.virtual.enabled` значение `true`.

![Рис. 3.4. Маршрутизация запросов трёх клиентов через два HTTP endpoint](images/03-4-endpoints-and-clients.png)

---

## 4. `JdbcTemplate` и Spring Data: как Spring создаёт репозиторий

Оба репозитория в проекте — интерфейсы в пакете `repository`. Разница в том, кто пишет реализацию и когда Spring превращает её в **bean**.

![Рис. 4. Два способа создания репозитория в проекте: JdbcTemplate и Spring Data JPA](images/04-0-repositories-overview.png)

### 4.1. `JdbcAccountRepository`: класс пишет разработчик

Интерфейс `AccountRepository` объявляет метод `findById(long id)`. Класс `JdbcAccountRepository` реализует его через `JdbcTemplate` и помечен `@Repository`.

Javadoc метода показывает запрос так, как его выполняют в консоли PostgreSQL:

```sql

select id, owner_name, balance
from lifecycle_jfr.accounts
where id = 1;
```

Как Spring создаёт этот **bean**:

1. Сканирование компонентов находит класс `JdbcAccountRepository` с `@Repository` и регистрирует `BeanDefinition` с именем `jdbcAccountRepository`.
2. Контейнер вызывает конструктор и передаёт **bean** `jdbcTemplate`.
3. **Bean** проходит фазы before и after. В фазе after `PersistenceExceptionTranslationPostProcessor` видит `@Repository` и возвращает CGLIB-**proxy** `JdbcAccountRepository$$SpringCGLIB$$0`.
4. `AccountServiceImpl` получает этот **proxy** как `AccountRepository`.

SQL в журнале пишет `JdbcTemplate` на уровне `DEBUG`:

```text
DEBUG o.s.jdbc.core.JdbcTemplate - Executing prepared SQL statement [select id, owner_name, balance from accounts where id = ?]
```

![Рис. 4.1. Создание JdbcAccountRepository и цепочка зависимостей к PostgreSQL](images/04-1-jdbc-account-repository.png)

### 4.2. `PaymentRepository`: класс создаёт Spring Data

`PaymentRepository` наследует `CrudRepository<Payment, Long>`. Класса-реализации в проекте нет.

Интерфейс объявляет два метода с запросами:

1. **Derived query** (запрос, выведенный из имени метода) `findByAccountIdOrderByCreatedAtDesc`. Spring Data разбирает имя: `findBy` — выборка, `AccountId` — условие, `OrderByCreatedAtDesc` — сортировка.
2. **`@Query` на JPQL** `sumAmountByAccountIdAndStatus`. JPQL пишется по именам класса и полей (`Payment`, `accountId`), а Hibernate переводит его в SQL.

Javadoc обоих методов показывает SQL так, как его выполняют в консоли PostgreSQL:

```sql

select id, account_id, amount, created_at, purpose, status
from lifecycle_jfr.payments
where account_id = 1
order by created_at desc;

select coalesce(sum(amount), 0)
from lifecycle_jfr.payments
where account_id = 1
  and status = 'COMPLETED';
```

Hibernate пишет сгенерированный SQL в журнал (`org.hibernate.SQL: DEBUG`) с псевдонимом таблицы `p1_0`:

```text
DEBUG org.hibernate.SQL - select p1_0.id,p1_0.account_id,p1_0.amount,p1_0.created_at,p1_0.purpose,p1_0.status from lifecycle_jfr.payments p1_0 where p1_0.account_id=? order by p1_0.created_at desc
DEBUG org.hibernate.SQL - select coalesce(sum(p1_0.amount),0) from lifecycle_jfr.payments p1_0 where p1_0.account_id=? and p1_0.status=?
```

Как Spring создаёт этот **bean**:

```plantuml

@startuml
skinparam dpi 140
skinparam sequenceFontSize 18
skinparam sequenceMessageAlign center
autonumber
participant "RepositoryConfigurationDelegate" as D
participant "Контейнер" as F
participant "JpaRepositoryFactoryBean" as FB
participant "PersistenceExceptionTranslationPostProcessor" as T

D -> F: BeanDefinition paymentRepository\nкласс JpaRepositoryFactoryBean
F -> FB: конструктор(PaymentRepository.class)
F -> FB: postProcessBeforeInitialization
F -> FB: afterPropertiesSet\nразбор методов, проверка запросов
F -> FB: postProcessAfterInitialization
F -> FB: getObject()
FB --> F: JDK-proxy $Proxy\nнад SimpleJpaRepository
F -> T: postProcessAfterInitialization(proxy)
T --> F: тот же proxy\nс ещё одним advisor
@enduml
```

Что происходит по шагам:

1. На этапе `BeanDefinition` `RepositoryConfigurationDelegate` находит интерфейс `PaymentRepository` и регистрирует **bean** `paymentRepository`. Класс этого **bean** — не интерфейс, а `JpaRepositoryFactoryBean`. В журнале это строка `Found 1 JPA repository interface`.
2. Контейнер создаёт `JpaRepositoryFactoryBean` и пропускает именно его через фазы before и after.
3. В `afterPropertiesSet()` фабрика разбирает методы интерфейса. Ошибку в имени derived query (например, `findByAcountId`) Spring показывает здесь, при старте, а не на первом запросе.
4. Контейнер вызывает `getObject()`. Фабрика возвращает JDK-**proxy**, который реализует `PaymentRepository`. Target этого **proxy** — `SimpleJpaRepository`: в нём готовые методы `findById`, `save`, `findAll`.
5. Готовый **proxy** проходит только фазу `postProcessAfterInitialization`. Фазы before у объекта из `FactoryBean` нет.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanPostProcessor.html

> In case of a FactoryBean, this callback will be invoked for both the FactoryBean instance and the objects created by the FactoryBean (as of Spring 2.0). The post-processor can decide whether to apply to either the FactoryBean or created objects or both through corresponding bean instanceof FactoryBean checks.

**Перевод:**

> Для FactoryBean этот callback вызывается и для самого экземпляра FactoryBean, и для объектов, которые FactoryBean создаёт (начиная со Spring 2.0). BPP сам решает, применяться ли к FactoryBean, к созданным объектам или к обоим, проверяя bean через instanceof FactoryBean.

Журнал `[lifecycle]` подтверждает эти шаги:

```text
[lifecycle] postProcessBeforeInitialization  bean=paymentRepository  type=JpaRepositoryFactoryBean
[lifecycle] postProcessAfterInitialization  bean=paymentRepository  type=JpaRepositoryFactoryBean
[lifecycle] postProcessAfterInitialization  bean=paymentRepository  type=$Proxy172  aopProxy=$Proxy172
```

![Рис. 4.2. Создание JDK Dynamic Proxy для PaymentRepository через JpaRepositoryFactoryBean](images/04-2-payment-repository.png)

### 4.3. Сравнение

| Вопрос | `JdbcAccountRepository` | `PaymentRepository` |
|---|---|---|
| Кто пишет реализацию | разработчик | Spring Data (`SimpleJpaRepository` и разбор методов) |
| Кто пишет SQL | разработчик, в строке | Hibernate, из имени метода или JPQL |
| Как появляется **bean** | сканирование `@Repository` | `JpaRepositoryFactoryBean.getObject()` |
| Класс **bean** в контейнере | `JdbcAccountRepository$$SpringCGLIB$$0` | `jdk.proxy2.$Proxy172` |
| Кто создал **proxy** | `PersistenceExceptionTranslationPostProcessor` в фазе after | сама фабрика; BPP только добавил **advisor** |
| Транзакция | только у сервиса | у методов `CrudRepository` своя (`SimpleJpaRepository` с `@Transactional(readOnly = true)`); внутри сервиса она присоединяется к транзакции сервиса |
| Когда выбирать | сложный SQL, отчёты, массовые операции, полный контроль над запросом | типовой CRUD и простые выборки по полям |

![Рис. 4.3. Сравнение ручного JdbcAccountRepository и проксируемого PaymentRepository](images/04-3-repositories-comparison.png)

---

## 5. Как Spring Boot создаёт `DataSource`

В записи JFR шаг `spring.beans.instantiate` для `dataSource` заканчивается на стеке `FlywayAutoConfiguration$FlywayConfiguration.flyway`. Значит, `DataSource` первым запросил Flyway, а не контроллер.

К этому моменту Spring Boot уже разобрал `DataSourceAutoConfiguration` и вложенный класс `DataSourceConfiguration$Hikari`. Метод `flyway()` запрашивает **bean** типа `DataSource`, и контейнер создаёт объект `HikariDataSource`.

Пул соединений при этом ещё не запущен. Spring Boot создаёт `HikariDataSource` конструктором без аргументов, а такой объект запускает пул только при первом вызове `getConnection()`.

- Источник: https://github.com/brettwooldridge/HikariCP/blob/dev/src/main/java/com/zaxxer/hikari/HikariDataSource.java

> The first call to getConnection() starts the pool.

**Перевод:**

> Первый вызов getConnection() запускает пул.

В проекте первым соединение запрашивает Flyway во время миграций. Журнал `[lifecycle]` показывает этот порядок:

1. BPP before и BPP after для `dataSource` типа `HikariDataSource`.
2. BPP before и BPP after для `flyway`.
3. BPP before для `flywayInitializer`.
4. Строки `HikariPool-1 - Starting...` и миграции Flyway до версии `4 - seed payments`.
5. BPP after для `flywayInitializer`.
6. BPP before для `entityManagerFactory`, затем запуск Hibernate и BPP after.
7. Только после этого конструктор `JdbcAccountRepository`.

Поэтому метод с `@PostConstruct` у `AccountServiceImpl` уже находит в таблице строку с `id = 1`, а Hibernate находит таблицу `payments`.

![Рис. 5. Автоконфигурация DataSource и связь HikariDataSource с потребителями](images/05-datasource-creation.png)

---

## 6. `BeanPostProcessor`: фазы before и after

Этот раздел — главный в документе.

**`BeanPostProcessor`** (BPP) — интерфейс контейнера Spring с двумя методами. Контейнер вызывает их для каждого созданного **bean**:

- `postProcessBeforeInitialization` — после внедрения зависимостей, но до методов инициализации;
- `postProcessAfterInitialization` — после методов инициализации.

Каждый метод получает **bean** и возвращает объект, который контейнер сохранит дальше. BPP может вернуть тот же объект или подменить его другим, например **proxy**.

**Proxy** (заместитель) — объект, который стоит перед исходным **bean**. Вызов метода сначала попадает в **proxy**, и только потом **proxy** передаёт вызов исходному объекту. Так Spring добавляет транзакции, кэш и асинхронный вызов, не меняя код класса.

Ниже показано, как контейнер инициализирует один **bean** в методе `AbstractAutowireCapableBeanFactory.initializeBean`.

```plantuml

@startuml
skinparam dpi 140
skinparam activityFontSize 22
skinparam activityDiamondFontSize 18
skinparam activityPadding 16
skinparam activityBackgroundColor #EEF5FF
skinparam activityBorderColor #2F6DB5

start
:Конструктор и внедрение зависимостей;
:Aware: setBeanName, setBeanFactory;
#FFF2CC:postProcessBeforeInitialization\nу каждого BPP по очереди;
note right
  ApplicationContextAwareProcessor
  ConfigurationPropertiesBindingPostProcessor
  CommonAnnotationBeanPostProcessor -> @PostConstruct
end note
#DDF0DD:afterPropertiesSet()\ncustom init-method;
#FCE8CC:postProcessAfterInitialization\nу каждого BPP по очереди;
note right
  AnnotationAwareAspectJAutoProxyCreator -> proxy для @Transactional
  PersistenceExceptionTranslationPostProcessor -> proxy для @Repository
end note
:В контейнер попадает объект,\nкоторый вернул последний BPP;
stop
@enduml
```

Что происходит по шагам:

1. Контейнер вызывает конструктор и внедряет зависимости. Объект собран, но ещё не инициализирован.
2. Контейнер вызывает методы интерфейсов `BeanNameAware`, `BeanClassLoaderAware`, `BeanFactoryAware`, если класс их реализует.
3. Контейнер по очереди вызывает `postProcessBeforeInitialization` у всех BPP. На этом шаге `ApplicationContextAwareProcessor` передаёт **bean** ссылки на контекст, а `CommonAnnotationBeanPostProcessor` вызывает метод с `@PostConstruct`.
4. Контейнер вызывает методы инициализации: `afterPropertiesSet()` и custom init-method (собственный метод инициализации, заданный в `@Bean(initMethod = "...")`).
5. Контейнер по очереди вызывает `postProcessAfterInitialization` у всех BPP. На этом шаге BPP семейства **auto-proxy** оборачивают **bean** в **proxy**, если к нему подходит хотя бы один **advisor**.
6. Контейнер сохраняет в кэше singleton и внедряет в другие **bean** объект, который вернул последний BPP. Для `AccountServiceImpl` это **proxy**.

![Рис. 6. Фазы postProcessBeforeInitialization, init и postProcessAfterInitialization в жизненном цикле bean](images/06-0-bpp-before-after.png)

### 6.1. Через `BeanPostProcessor` проходит каждый bean

Контейнер не выбирает, какие **bean** передавать в BPP. Он передаёт через весь список BPP каждый **bean**: прикладной (`accountServiceImpl`) и инфраструктурный (`dataSource`, `flyway`, `jdbcTemplate`, `entityManagerFactory`, `transactionManager`).

Поэтому в журнале `[lifecycle]` видны строки `postProcessBeforeInitialization` и `postProcessAfterInitialization` для `jdbcTemplate`. Эти строки не означают, что BPP настраивает `JdbcTemplate`. Они означают только одно: `JdbcTemplate`, как и любой **bean**, прошёл через список BPP.

Большинство BPP проверяет тип **bean** или его аннотации и возвращает тот же объект. Для `JdbcTemplate` ни один BPP ничего не изменил: после фазы after в контейнере лежит объект класса `JdbcTemplate`, а не **proxy**. Вывод `[proxy]` это подтверждает:

```text
[proxy] jdbcTemplate  class=org.springframework.jdbc.core.JdbcTemplate
[proxy]     не AOP-прокси
```

Для `jdbcAccountRepository` результат другой: в фазе after BPP подменяет объект на **proxy** (раздел 6.5).

![Рис. 6.1. Прохождение каждого bean через общий список BeanPostProcessor](images/06-1-every-bean-through-bpp.png)

### 6.2. Порядок `BeanPostProcessor` в проекте

`BeanPostProcessorChain` печатает список BPP в том порядке, в котором контейнер их вызывает:

```text
[bpp] 1. org.springframework.context.support.ApplicationContextAwareProcessor
[bpp] 2. org.springframework.boot.web.server.servlet.context.WebApplicationContextServletContextAwareProcessor
[bpp] 3. org.springframework.context.annotation.ConfigurationClassPostProcessor$ImportAwareBeanPostProcessor
[bpp] 4. org.springframework.context.support.PostProcessorRegistrationDelegate$BeanPostProcessorChecker
[bpp] 5. org.springframework.boot.context.properties.ConfigurationPropertiesBindingPostProcessor
[bpp] 6. org.springframework.boot.jdbc.autoconfigure.HikariJdbcConnectionDetailsBeanPostProcessor
[bpp] 7. org.springframework.aop.aspectj.annotation.AnnotationAwareAspectJAutoProxyCreator
[bpp] 8. org.springframework.dao.annotation.PersistenceExceptionTranslationPostProcessor
[bpp] 9. com.example.lifecycle.jfr.LifecycleTraceProcessor
[bpp] 10. org.springframework.boot.micrometer.metrics.autoconfigure.MeterRegistryPostProcessor
[bpp] 11. org.springframework.boot.data.autoconfigure.metrics.MetricsRepositoryMethodInvocationListenerBeanPostProcessor
[bpp] 12. org.springframework.data.web.config.ProjectingArgumentResolverRegistrar$ProjectingArgumentResolverBeanPostProcessor
[bpp] 13. org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointConfiguration$HealthEndpointGroupsBeanPostProcessor
[bpp] 14. org.springframework.boot.micrometer.observation.autoconfigure.ObservationRegistryPostProcessor
[bpp] 15. org.springframework.boot.web.server.WebServerFactoryCustomizerBeanPostProcessor
[bpp] 16. org.springframework.boot.web.error.ErrorPageRegistrarBeanPostProcessor
[bpp] 17. org.springframework.orm.jpa.support.PersistenceAnnotationBeanPostProcessor
[bpp] 18. org.springframework.context.annotation.CommonAnnotationBeanPostProcessor
[bpp] 19. org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor
[bpp] 20. org.springframework.context.support.ApplicationListenerDetector
```

Из этого списка следуют три важных факта.

**Первый факт: собственный BPP вызывается раньше `@PostConstruct`.** `LifecycleTraceProcessor` стоит девятым, а `CommonAnnotationBeanPostProcessor` — восемнадцатым. `CommonAnnotationBeanPostProcessor` реализует `MergedBeanDefinitionPostProcessor`, и при регистрации Spring переносит такие внутренние BPP в конец списка. Туда же попал `PersistenceAnnotationBeanPostProcessor` (17): он внедряет `EntityManager` в поля с `@PersistenceContext`.

- Источник: https://github.com/spring-projects/spring-framework/blob/main/spring-context/src/main/java/org/springframework/context/support/PostProcessorRegistrationDelegate.java

> Finally, re-register all internal BeanPostProcessors.

**Перевод:**

> Наконец, повторно зарегистрировать все внутренние BeanPostProcessor.

**Второй факт: собственный BPP в фазе after получает уже proxy.** `AnnotationAwareAspectJAutoProxyCreator` (7) и `PersistenceExceptionTranslationPostProcessor` (8) реализуют `Ordered`, а `LifecycleTraceProcessor` не реализует. Spring вызывает BPP с `Ordered` раньше BPP без порядка. Поэтому `LifecycleTraceProcessor` видит класс `AccountServiceImpl$$SpringCGLIB$$0`, а не `AccountServiceImpl`.

**Третий факт: какой auto-proxy creator стоит седьмым, зависит от classpath.** Пока в проекте не было Spring Data JPA, на месте 7 стоял `InfrastructureAdvisorAutoProxyCreator`. Зависимость `spring-data-jpa` приносит библиотеку `aspectjweaver`. Автоконфигурация AOP Spring Boot видит AspectJ на classpath и регистрирует `AnnotationAwareAspectJAutoProxyCreator`. Он учитывает и инфраструктурные **advisors** (`@Transactional`), и аспекты `@Aspect` приложения.

![Рис. 6.2. Порядок выполнения BeanPostProcessor в проекте lifecycle-jfr](images/06-2-bpp-order.png)

### 6.3. `postProcessBeforeInitialization`

**Когда вызывается.** Контейнер вызывает этот метод после внедрения зависимостей и после **callbacks** `BeanNameAware`, `BeanClassLoaderAware`, `BeanFactoryAware`. Методы инициализации ещё не выполнены, **proxy** ещё нет.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanPostProcessor.html

> Apply this BeanPostProcessor to the given new bean instance before any bean initialization callbacks (like InitializingBean's afterPropertiesSet or a custom init-method). The bean will already be populated with property values.

**Перевод:**

> Применить этот BeanPostProcessor к новому экземпляру bean до любых callbacks инициализации (например, afterPropertiesSet из InitializingBean или custom init-method). К этому моменту bean уже заполнен значениями свойств.

**Кто работает в этой фазе:**

| BPP | Что делает в фазе before |
|---|---|
| `ApplicationContextAwareProcessor` | вызывает `setEnvironment()`, `setApplicationStartup()`, `setApplicationContext()` и другие методы `Aware` уровня контекста |
| `ConfigurationPropertiesBindingPostProcessor` | заполняет классы с `@ConfigurationProperties` значениями из `application.yml` |
| `CommonAnnotationBeanPostProcessor` | вызывает метод с `@PostConstruct` |
| собственный BPP приложения | проверяет **bean** или заполняет служебные поля |

**Что видно в проекте.** Для `accountServiceImpl` журнал показывает такой порядок: `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` собственного BPP → `postConstruct`. Метод `setApplicationStartup` вызывает `ApplicationContextAwareProcessor` (BPP номер 1), а `@PostConstruct` вызывает `CommonAnnotationBeanPostProcessor` (BPP номер 18).

**Пример из рабочего проекта.** В платёжном сервисе есть класс `PaymentGatewayProperties` с `@ConfigurationProperties("payment.gateway")` и `@Validated`. В фазе before `ConfigurationPropertiesBindingPostProcessor` заполняет поля `url` и `timeout` из `application.yml` и проверяет их (проверку выполняет Bean Validation из `spring-boot-starter-validation`). Если `payment.gateway.url` не задан, приложение не стартует. Ошибку видно сразу при развёртывании, а не на первом платеже.

![Рис. 6.3. Цепочка вызовов на фазе postProcessBeforeInitialization](images/06-3-before-initialization.png)

### 6.4. Инициализация между before и after

Между двумя фазами BPP контейнер вызывает методы инициализации **bean**: сначала `afterPropertiesSet()` из `InitializingBean`, затем custom init-method.

В проекте это видно на трёх инфраструктурных **bean**:

1. **`jdbcTemplate`.** Класс `JdbcTemplate` наследует `JdbcAccessor`, а `JdbcAccessor` реализует `InitializingBean`. В `afterPropertiesSet()` он заранее создаёт `SQLExceptionTranslator`, но только при `lazyInit = false`. По умолчанию `lazyInit = true`, поэтому транслятор появится при первом `SQLException`.
2. **`flywayInitializer`.** Класс `FlywayMigrationInitializer` реализует `InitializingBean`. В его `afterPropertiesSet()` Flyway выполняет миграции. Поэтому строки миграций в журнале стоят между BPP before и BPP after этого **bean**.
3. **`entityManagerFactory`.** Класс `LocalContainerEntityManagerFactoryBean` в `afterPropertiesSet()` поднимает Hibernate. Поэтому строки `HHH...` и `Initialized JPA EntityManagerFactory` стоят между BPP before и BPP after этого **bean**.

- Источник: https://docs.spring.io/spring-boot/api/java/org/springframework/boot/flyway/autoconfigure/FlywayMigrationInitializer.html

> InitializingBean used to trigger Flyway migration through the FlywayMigrationStrategy.

**Перевод:**

> InitializingBean, который запускает миграцию Flyway через FlywayMigrationStrategy.

**Пример из рабочего проекта.** В `afterPropertiesSet()` у `entityManagerFactory` Hibernate читает классы `@Entity`, строит метамодель и проверяет схему (`ddl-auto: validate`). Если в таблице `orders` нет колонки `status`, приложение падает на этом шаге, ещё до приёма запросов. В `lifecycle-jfr` так проверяется таблица `payments`.

![Рис. 6.4. Порядок вызовов инициализации bean: @PostConstruct, afterPropertiesSet и initMethod](images/06-4-init-between-before-after.png)

### 6.5. `postProcessAfterInitialization` и auto-proxy

**Когда вызывается.** Контейнер вызывает этот метод после всех методов инициализации. **Bean** полностью готов, поэтому именно здесь BPP оборачивают его в **proxy**.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanPostProcessor.html

> Typically, post-processors that populate beans via marker interfaces or the like will implement postProcessBeforeInitialization(Object, String), while post-processors that wrap beans with proxies will normally implement postProcessAfterInitialization(Object, String).

**Перевод:**

> Как правило, BPP, которые заполняют bean через интерфейсы-маркеры и подобные механизмы, реализуют postProcessBeforeInitialization(Object, String), а BPP, которые оборачивают bean в proxy, обычно реализуют postProcessAfterInitialization(Object, String).

**Что такое auto-proxy.** **Auto-proxy** (автоматическое создание proxy) — механизм, в котором BPP сам решает, нужен ли **bean** **proxy**. Решение строится на **advisors**.

**Advisor** — объект Spring AOP из двух частей. Простыми словами это правило на **proxy**. Коротко — пункт 1.1.

- **pointcut** — какие классы и методы подходят, например методы с `@Transactional`;
- **advice** — код, который выполняется вокруг подходящего метода, например `TransactionInterceptor` открывает и завершает транзакцию.

Для каждого **bean** BPP семейства auto-proxy ищет **advisors**, чей **pointcut** подходит к классу **bean**. Если такие **advisors** есть, BPP возвращает **proxy**. Если нет, BPP возвращает исходный объект.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/aop/framework/autoproxy/AbstractAutoProxyCreator.html

> BeanPostProcessor implementation that wraps each eligible bean with an AOP proxy, delegating to specified interceptors before invoking the bean itself.

**Перевод:**

> Реализация BeanPostProcessor, которая оборачивает каждый подходящий bean в AOP-proxy и перед вызовом самого bean передаёт управление заданным перехватчикам.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/aop/framework/autoproxy/AbstractAdvisorAutoProxyCreator.html

> Generic auto proxy creator that builds AOP proxies for specific beans based on detected Advisors for each bean.

**Перевод:**

> Общий создатель auto-proxy, который строит AOP-proxy для конкретных bean на основе advisors, найденных для каждого bean.

**Какие BPP создают proxy в проекте.** В проекте **proxy** создают два разных BPP:

1. **`AnnotationAwareAspectJAutoProxyCreator`** оборачивает `AccountServiceImpl` и `PaymentServiceImpl`. У каждого **proxy** один **advisor** — `BeanFactoryTransactionAttributeSourceAdvisor`, его **advice** — `TransactionInterceptor`. Почему здесь именно этот BPP, объясняет третий факт раздела 6.2.
2. **`PersistenceExceptionTranslationPostProcessor`** оборачивает `JdbcAccountRepository`, потому что класс помечен `@Repository`. У **proxy** **advisor** `PersistenceExceptionTranslationAdvisor`: он переводит исключения доступа к данным в иерархию `DataAccessException`. Транзакцию этот **proxy** не открывает.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/dao/annotation/PersistenceExceptionTranslationPostProcessor.html

> Bean post-processor that automatically applies persistence exception translation to any bean marked with Spring's @Repository annotation, adding a corresponding PersistenceExceptionTranslationAdvisor to the exposed proxy (either an existing AOP proxy or a newly generated proxy that implements all of the target's interfaces).

**Перевод:**

> BPP, который автоматически применяет трансляцию исключений персистентности к каждому bean с аннотацией Spring @Repository. Он добавляет соответствующий PersistenceExceptionTranslationAdvisor к открытому наружу proxy: к уже существующему AOP-proxy или к новому proxy, который реализует все интерфейсы целевого объекта.

Цитата описывает оба случая, и в проекте видны оба. Для `JdbcAccountRepository` BPP создаёт новый **proxy**. Для `paymentRepository` **proxy** уже создал `JpaRepositoryFactoryBean`, и BPP только добавляет в него свой **advisor**.

Вывод `[proxy]`:

```text
[proxy] jdbcAccountRepository  class=com.example.lifecycle.repository.jdbc.JdbcAccountRepository$$SpringCGLIB$$0
[proxy]     target=com.example.lifecycle.repository.jdbc.JdbcAccountRepository
[proxy]     advisor=org.springframework.dao.annotation.PersistenceExceptionTranslationAdvisor
[proxy] accountServiceImpl  class=com.example.lifecycle.service.impl.AccountServiceImpl$$SpringCGLIB$$0
[proxy]     target=com.example.lifecycle.service.impl.AccountServiceImpl
[proxy]     advisor=org.springframework.transaction.interceptor.BeanFactoryTransactionAttributeSourceAdvisor
[proxy] paymentRepository  class=jdk.proxy2.$Proxy172
[proxy]     target=org.springframework.data.jpa.repository.support.SimpleJpaRepository
[proxy]     advisor=DefaultPointcutAdvisor  advice=CrudMethodMetadataPopulatingMethodInterceptor
[proxy]     advisor=DefaultPointcutAdvisor  advice=PersistenceExceptionTranslationInterceptor
[proxy]     advisor=DefaultPointcutAdvisor  advice=TransactionInterceptor
[proxy]     advisor=DefaultPointcutAdvisor  advice=QueryExecutorMethodInterceptor
[proxy]     advisor=DefaultPointcutAdvisor  advice=ImplementationMethodExecutionInterceptor
[proxy]     advisor=org.springframework.dao.annotation.PersistenceExceptionTranslationAdvisor
```

Строки с **advisors** у `paymentRepository` здесь сокращены: в консоли имена классов полные.

**Почему у сервисов CGLIB, а у `paymentRepository` JDK-proxy.** `AccountServiceImpl` реализует интерфейс `AccountService`, но Spring Boot по умолчанию создаёт **proxy** классов (`spring.aop.proxy-target-class=true`). Поэтому **proxy** сервиса — подкласс CGLIB с суффиксом `$$SpringCGLIB$$0`. `paymentRepository` строит не auto-proxy creator, а фабрика Spring Data. Она создаёт JDK-**proxy** по интерфейсу `PaymentRepository`, потому что класса для наследования у репозитория нет.

**Что делают advisors `paymentRepository`.** `QueryExecutorMethodInterceptor` выполняет derived query и `@Query`. `ImplementationMethodExecutionInterceptor` передаёт `findById` и `save` в `SimpleJpaRepository`. `TransactionInterceptor` открывает транзакцию методов `CrudRepository`, если вызывающий код её ещё не открыл.

**Пример из рабочего проекта.** В сервисе заказов `OrderService.placeOrder()` помечен `@Transactional`. В фазе after auto-proxy creator оборачивает `OrderService` в **proxy**, и `OrderController` получает этот **proxy**. Когда `placeOrder()` сохраняет заказ и затем бросает `PaymentDeclinedException` (наследник `RuntimeException`), **proxy** откатывает транзакцию, и строка заказа в базе не остаётся.

**Пример из рабочего проекта для `@Repository`.** Класс `CustomerDao` с `@Repository` работает с `EntityManager` напрямую. При дубликате email Hibernate бросает `ConstraintViolationException`. **Proxy** от `PersistenceExceptionTranslationPostProcessor` переводит его в `DataIntegrityViolationException`. `@RestControllerAdvice` ловит `DataIntegrityViolationException` и возвращает HTTP 409, не завися от Hibernate.

В `JdbcAccountRepository` этот перевод почти не заметен: `JdbcTemplate` сам переводит `SQLException` в `DataAccessException`. **Proxy** всё равно создаётся, потому что решение принимает аннотация `@Repository`, а не код внутри класса.

![Рис. 6.5. Цепочка postProcessAfterInitialization и оборачивание bean в AOP proxy](images/06-5-after-initialization-autoproxy.png)

### 6.6. Что получили bean проекта

| Bean | Что сделали BPP before | Инициализация между фазами | Что сделали BPP after | Что лежит в контейнере |
|---|---|---|---|---|
| `dataSource` | ничего не изменили | — | ничего не изменили | `HikariDataSource`, пул ещё не запущен |
| `flywayInitializer` | ничего не изменили | `afterPropertiesSet()` выполняет миграции | ничего не изменили | `FlywayMigrationInitializer` |
| `entityManagerFactory` | ничего не изменили | `afterPropertiesSet()` поднимает Hibernate | ничего не изменили | `EntityManagerFactory` (JDK-**proxy**, его возвращает `getObject()` фабрики) |
| `jdbcTemplate` | ничего не изменили | `afterPropertiesSet()` из `JdbcAccessor` | ничего не изменили: ни один **advisor** не подошёл | `JdbcTemplate` |
| `jdbcAccountRepository` | ничего не изменили | — | `PersistenceExceptionTranslationPostProcessor` создал **proxy** | `JdbcAccountRepository$$SpringCGLIB$$0` |
| `accountServiceImpl` | `setApplicationStartup()`, затем `@PostConstruct` | `afterPropertiesSet()` | `AnnotationAwareAspectJAutoProxyCreator` создал **proxy** | `AccountServiceImpl$$SpringCGLIB$$0` |
| `paymentRepository` | обработали `JpaRepositoryFactoryBean` | разбор методов интерфейса | **proxy** создала фабрика, BPP добавил **advisor** | `jdk.proxy2.$Proxy172` |
| `paymentServiceImpl` | ничего не изменили | — | `AnnotationAwareAspectJAutoProxyCreator` создал **proxy** | `PaymentServiceImpl$$SpringCGLIB$$0` |
| `dataSourceProbeConfig` | `@PostConstruct` | — | ничего не изменили | `DataSourceProbeConfig$$SpringCGLIB$$0` |

У `dataSourceProbeConfig` класс CGLIB появился раньше всех BPP. `ConfigurationClassPostProcessor` ещё на этапе `BeanDefinition` заменяет класс `@Configuration` подклассом CGLIB, поэтому конструктор уже вызывается у подкласса. Это не AOP-**proxy**: у объекта нет **advisors**, и журнал помечает его как `configurationSubclass=`, а не `aopProxy=`.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/ConfigurationClassPostProcessor.html

> Prepare the Configuration classes for servicing bean requests at runtime by replacing them with CGLIB-enhanced subclasses.

**Перевод:**

> Подготовить классы Configuration к обслуживанию запросов bean во время работы, заменив их подклассами, расширенными через CGLIB.

![Рис. 6.6. Итог прохождения bean проекта через BeanPostProcessor и auto-proxy](images/06-6-project-beans-result.png)

---

## 7. Жизненный цикл `accountServiceImpl` по шагам

События `BEAN` записываются в момент **callback**. Поэтому их порядок совпадает с настоящим порядком жизненного цикла.

```plantuml

@startuml
skinparam dpi 140
skinparam sequenceFontSize 18
skinparam sequenceMessageAlign center
autonumber
participant "AbstractAutowireCapableBeanFactory" as F
participant "AccountServiceImpl" as S
participant "ApplicationContextAwareProcessor" as A
participant "LifecycleTraceProcessor" as B
participant "CommonAnnotationBeanPostProcessor" as C
participant "AnnotationAwareAspectJAutoProxyCreator" as P

F -> S: constructor(AccountRepository)
F -> S: setBeanName
F -> A: postProcessBeforeInitialization
A -> S: setApplicationStartup
F -> B: postProcessBeforeInitialization
F -> C: postProcessBeforeInitialization
C -> S: @PostConstruct warmAccountTable
F -> S: afterPropertiesSet
F -> P: postProcessAfterInitialization
P --> F: proxy AccountServiceImpl$$SpringCGLIB$$0
F -> B: postProcessAfterInitialization (получает proxy)
@enduml
```

Что происходит по шагам:

1. **Конструктор.** `ConstructorResolver.autowireConstructor` вызывает конструктор и передаёт `AccountRepository`. Журнал пишет тип зависимости: `JdbcAccountRepository$$SpringCGLIB$$0`. Репозиторий уже прошёл свой жизненный цикл и стал **proxy**, а **callbacks** сервиса ещё не вызывались.
2. **`setBeanName`.** Метод `AbstractAutowireCapableBeanFactory.invokeAwareMethods` передаёт **bean** его имя `accountServiceImpl`.
3. **`setApplicationStartup`.** `ApplicationContextAwareProcessor` в фазе before передаёт объект `ApplicationStartup`.
4. **`postProcessBeforeInitialization` собственного BPP.** `LifecycleTraceProcessor` записывает событие. `@PostConstruct` ещё не вызван.
5. **`@PostConstruct`.** `CommonAnnotationBeanPostProcessor` вызывает `warmAccountTable`. Метод читает счёт с `id = 1` и пишет `seedRowsChecked=1`. В журнале перед этой строкой стоит SQL от `JdbcTemplate`.
6. **`afterPropertiesSet`.** Метод `invokeInitMethods` вызывает его сразу после фазы before.
7. **`postProcessAfterInitialization`.** `AnnotationAwareAspectJAutoProxyCreator` возвращает **proxy**. Собственный BPP уже получает **proxy** и пишет `aopProxy=AccountServiceImpl$$SpringCGLIB$$0`.

Конструктор контроллера печатает `AccountService type=AccountServiceImpl$$SpringCGLIB$$0`. Контроллер получил **proxy**, а не исходный объект. Поэтому `GET /accounts/{id}` проходит через `TransactionInterceptor`.

При остановке JVM контейнер вызывает:

1. `preDestroy` — `InitDestroyAnnotationBeanPostProcessor.postProcessBeforeDestruction` вызывает метод с `@PreDestroy`.
2. `destroy` — `DisposableBeanAdapter` вызывает `DisposableBean.destroy()`.

![Рис. 7. Полный жизненный цикл accountServiceImpl от создания до закрытия контекста](images/07-account-service-lifecycle.png)

---

## 8. Примеры из рабочего проекта по фазам

На собеседовании часто просят пример из реального проекта для конкретной фазы. Таблица связывает каждую фазу с типичной задачей бизнес-приложения на Spring Boot.

| Фаза | Пример из рабочего проекта |
|---|---|
| `BeanDefinition` и `BeanFactoryPostProcessor` | `@ConditionalOnProperty(name = "app.kafka.enabled")` решает, регистрировать ли `OrderEventsConsumer`. На тестовом стенде без Kafka определение **bean** не появляется. `PropertySourcesPlaceholderConfigurer` подставляет `${PAYMENT_URL}` из переменной окружения. Spring Data регистрирует `BeanDefinition` для каждого интерфейса репозитория. |
| Конструктор | `OrderService` получает `OrderRepository` и `PaymentClient` через конструктор в поля `final`. В конструкторе нельзя обращаться к базе: **proxy** ещё нет, транзакции не будет. |
| Внедрение в поля и `@Value` | Поле `@Value("${payment.retry.max-attempts:3}") int maxAttempts` заполняется после конструктора. |
| `Aware` | `ReportService` реализует `ApplicationContextAware` и при каждом вызове берёт из контекста **bean** с `scope = prototype`, например новый `ReportBuilder` на каждый отчёт. |
| `postProcessBeforeInitialization` | `ConfigurationPropertiesBindingPostProcessor` заполняет `PaymentGatewayProperties` из `application.yml` и проверяет `@Validated` (нужен `spring-boot-starter-validation`). Пустой `url` останавливает старт приложения. |
| `@PostConstruct` | `CurrencyDirectory` загружает справочник валют из базы в `Map<String, Currency>`. `PaymentStrategyRegistry` превращает внедрённый `List<PaymentStrategy>` в `Map<PaymentType, PaymentStrategy>` и падает, если для типа `CARD` нет стратегии. `@Transactional` в `@PostConstruct` не работает. |
| `afterPropertiesSet()` | Обычно это код фреймворка: `LocalContainerEntityManagerFactoryBean` поднимает Hibernate, `FlywayMigrationInitializer` выполняет миграции, `JpaRepositoryFactoryBean` разбирает методы репозитория и падает на опечатке в имени derived query. В прикладном коде вместо него пишут `@PostConstruct`. |
| custom init-method | Сторонний SFTP-клиент без аннотаций Spring объявляют как `@Bean(initMethod = "connect", destroyMethod = "disconnect")`. |
| `postProcessAfterInitialization` | `OrderService` с `@Transactional` получает транзакционный **proxy**. `NotificationService` с `@Async` получает **proxy**, который отправляет письмо в отдельном потоке. `TariffService` с `@Cacheable` получает **proxy** с кэшем. |
| После создания всех singleton | Метод с `@EventListener(ApplicationReadyEvent.class)` вызывает транзакционный `CacheWarmupService.warmUp()` другого **bean**: **proxy** уже готов, транзакция работает. |
| `SmartLifecycle` | Встроенный Tomcat и контейнеры слушателей Kafka (`@KafkaListener`) стартуют по фазам и останавливаются в обратном порядке. При `server.shutdown=graceful` Tomcat дожидается текущих запросов. |
| Уничтожение | `@PreDestroy` в `AuditBuffer` сбрасывает накопленные записи аудита в базу и закрывает `ExecutorService`. Пул HikariCP закрывается методом `close()`, который Spring находит у `@Bean` автоматически. |

![Рис. 8. Распределение примеров из проекта lifecycle-jfr по фазам жизненного цикла](images/08-real-project-phases.png)

---

## 9. Транзакция на запросе

Три клиента одновременно вызывают `AccountServiceImpl.findById`, затем `PaymentServiceImpl.findByAccount`. В JFR у каждого вызова четыре события:

1. `TX methodEnter` — стек `TransactionInterceptor.invoke` → `TransactionAspectSupport.invokeWithinTransaction` → сам метод. Поток **virtual**.
2. `TX beforeCommit` — `AbstractPlatformTransactionManager.processCommit`, транзакция `readOnly`.
3. `TX afterCommit`.
4. `TX afterCompletion committed`.

Без **proxy** из фазы after этого стека не было бы. `TransactionInterceptor` никто не вызывает вручную: его добавил **advisor**, который auto-proxy creator нашёл для `@Transactional`.

В `PaymentServiceImpl.findByAccount` два запроса к `PaymentRepository`. У методов `PaymentRepository` есть свой `TransactionInterceptor`, но новую транзакцию он не открывает: по умолчанию `@Transactional` присоединяется к уже открытой транзакции сервиса. Поэтому оба `select` идут в одной транзакции и через одно соединение.

![Рис. 9. Прохождение HTTP-запроса через транзакционный proxy и события TX в JFR](images/09-request-transaction.png)

---

## 10. Виртуальные потоки трёх клиентов

`ConcurrentAccountRequests` создаёт фабрику `Thread.ofVirtual().name("user-", 1)` и передаёт её в `Executors.newThreadPerTaskExecutor`.

В записи три события `VIRTUAL start` для `user-1`, `user-2`, `user-3`. После них идут события `TX methodEnter` с `id=1`, `id=2`, `id=3`.

Ответ в консоли (тела ответов платежей сокращены):

```text
[demo] user-1  GET /accounts/1  200  {"id":1,"ownerName":"Ann Smith","balance":1000.00}
[demo] user-1  GET /accounts/1/payments  200  {"accountId":1,"completedTotal":2620.00,"payments":[{"id":3,...,"status":"DECLINED",...}, ...]}
[demo] user-2  GET /accounts/2  200  {"id":2,"ownerName":"Bob Jones","balance":250.50}
[demo] user-2  GET /accounts/2/payments  200  {"accountId":2,"completedTotal":45.00,"payments":[...]}
[demo] user-3  GET /accounts/3  200  {"id":3,"ownerName":"Carol Lee","balance":75.00}
[demo] user-3  GET /accounts/3/payments  200  {"accountId":3,"completedTotal":15.50,"payments":[...]}
```

У счёта 1 три платежа: `2500.00` и `120.00` проведены, `89.90` отклонён. Поэтому `completedTotal` равен `2620.00`: запрос с `@Query` складывает только платежи в состоянии `COMPLETED`.

Стартовые **callbacks** **bean** выполняются на **platform**-потоке, который запускает Spring. Запросы уже выполняются на **virtual**-потоках.

Если виртуальный поток `user-N` ждёт и не может отцепиться от **carrier**, JVM создаёт событие `jdk.VirtualThreadPinned`. Как его включить в ту же запись — пункт 2.6.

![Рис. 10. Platform-поток старта Spring и виртуальные потоки трёх клиентов user-1, user-2, user-3](images/10-virtual-threads-clients.png)

---

## 11. Как запускать

### 11.1. PostgreSQL

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr/src/main/resources/docker-lifecycle-jfr
cp .env.example .env
docker compose up -d
docker exec lifecycle-jfr-postgres pg_isready -U app -d lifecycle_jfr
```

База `lifecycle_jfr`, пользователь `app`, пароль `app`, порт хоста **5436**. Таблицы создаёт Flyway при старте приложения, а не init-скрипт Docker.

![Рис. 11.1. Подготовка конфигурации и запуск контейнера PostgreSQL в Docker](images/11-1-run-postgresql.png)

### 11.2. Приложение

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun
```

На Windows без WSL выполните `gradlew.bat bootRun` из той же папки. Из IntelliJ IDEA запускайте конфигурацию `LifecycleJfrApplication`.

После строки `Started LifecycleJfrApplication` в консоли появятся блоки `[bpp]`, `[proxy]`, `[demo]` и `=== JFR: жизненный цикл бина ===`. Приложение продолжает слушать `http://127.0.0.1:8086`. Повторить запросы вручную:

```bash

curl http://127.0.0.1:8086/accounts/1
curl http://127.0.0.1:8086/accounts/1/payments
```

Если порт 8086 занят, запустите на другом порту:

```bash

./gradlew bootRun --args="--server.port=8087"
```

Остановка: `Ctrl+C`. При выходе в консоли ещё раз появятся `preDestroy` и `destroy`.

![Рис. 11.2. Запуск Spring Boot, вывод консоли, ручные запросы и остановка приложения](images/11-2-run-application.png)

### 11.3. Повторно напечатать запись

После старта файл записи лежит в `lifecycle-jfr/build/lifecycle.jfr`. Печать без повторного старта:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew printLifecycleJfr
```

Просмотр всех событий Spring утилитой JDK:

```bash

jfr print --events org.springframework.core.metrics.jfr.FlightRecorderStartupEvent lifecycle-jfr/build/lifecycle.jfr
```

Короткое имя `StartupEvent` ничего не напечатает: `jfr print` ищет событие по полному значению `@Name`.

![Рис. 11.3. Повторное чтение сохранённого файла lifecycle.jfr без запуска приложения](images/11-3-reprint-recording.png)

---

## 12. Как смотреть самому

### 12.1. Консоль: `[lifecycle]`, `[bpp]`, `[proxy]`, SQL

| Префикс | Когда появляется | Что искать |
|---|---|---|
| `[lifecycle]` | во время старта, в момент **callback** | порядок шагов каждого **bean** |
| `[bpp]` | после `Started` | позиция собственного BPP и `CommonAnnotationBeanPostProcessor` |
| `[proxy]` | после `Started` | какие **bean** стали **proxy** и какие у них **advisors** |
| `o.s.jdbc.core.JdbcTemplate` | на старте и на запросе | SQL, который написал разработчик |
| `org.hibernate.SQL` | на запросе | SQL, который Hibernate сгенерировал из derived query и JPQL |

Для `accountServiceImpl` строки `[lifecycle]` идут в таком порядке: `constructor` → `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` → `postConstruct` → `afterPropertiesSet` → `postProcessAfterInitialization` с `aopProxy=`.

Для `jdbcTemplate` строки `postProcessBeforeInitialization` и `postProcessAfterInitialization` идут без пометки `aopProxy=`. Это значит, что **bean** прошёл через BPP без изменений.

Для `paymentRepository` первые две строки показывают тип `JpaRepositoryFactoryBean`, а третья — `$Proxy…`. Это объект из `getObject()`.

![Рис. 12.1. Структура консольного вывода Spring Boot: префиксы и логи SQL](images/12-1-console-output.png)

### 12.2. Файл `.jfr` и фильтр

Печать делит события на четыре группы:

- `STARTUP` — фазы контейнера и `instantiate` нужных **bean**;
- `BEAN` — **callbacks** жизненного цикла;
- `VIRTUAL` — только потоки `user-*`;
- `TX` — транзакции методов сервисов.

Под строками `BEAN` и `TX` напечатаны кадры стека из пакетов `org.springframework` и `com.example.lifecycle`. По ним видно, какой класс контейнера выполнил шаг: `AbstractAutowireCapableBeanFactory.doCreateBean`, `InitDestroyAnnotationBeanPostProcessor`, `TransactionInterceptor`.

События `STARTUP` с `instantiate` отсортированы по началу шага. Внешний **bean** (`accountController`) начинает создаваться раньше своих зависимостей, поэтому в блоке `STARTUP` контроллер может стоять выше `dataSource`. Настоящий порядок **callbacks** показывает блок `BEAN`: сначала `dataSource`, потом Flyway, потом Hibernate, потом репозиторий, потом сервис.

Условие записи задано в двух местах:

1. `LifecycleRecording.start` включает только перечисленные типы событий и не включает GC, сэмплы CPU и загрузку классов.
2. `LifecycleTraceProcessor` и `PrintLifecycleRecording` отбрасывают служебные **bean** Spring Boot: health, metrics, properties.

![Рис. 12.2. Двухступенчатая фильтрация записи .jfr и четыре группы событий в консоли](images/12-2-jfr-file-and-filter.png)

### 12.3. Java Mission Control

Откройте `lifecycle-jfr/build/lifecycle.jfr` в Java Mission Control (JMC). События Spring лежат в категории **Spring Application**, события проекта — в **Lifecycle Demo**. Если событий не видно, в Event Browser включите типы `Bean lifecycle step` и `Service transaction`.

![Рис. 12.3. Просмотр файла lifecycle.jfr в Java Mission Control (Event Browser)](images/12-3-java-mission-control.png)

---

## 13. Практические задания по шагам

Задания на каждый из одиннадцати шагов конспекта лежат в каталоге [lessons](lessons/README.md): один шаг — один урок. Там же команды запуска, какие строки искать в консоли и как включить сценарий свойством `lifecycle.practice.*`.

![Рис. 13. Связь 11 шагов конспекта с практическими уроками в lessons/README.md](images/13-practice-lessons.png)
