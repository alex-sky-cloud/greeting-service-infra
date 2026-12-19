# Трассировка жизненного цикла бина через JFR

Проект `lifecycle-jfr` показывает на обычном Spring Boot, в каком порядке контейнер создаёт бины, вызывает `@PostConstruct`, вешает транзакционный прокси и открывает транзакцию на запросе. Запись идёт в JDK Flight Recorder. В консоль попадают только нужные шаги, не вся JVM.

Стек не реактивный: Java 27, Spring Boot 4, MVC, JDBC, Flyway, PostgreSQL. Три клиента после старта сами читают счета виртуальными потоками через `Executors`.

---

## Оглавление

- [1. Зачем этот проект](#1-зачем-этот-проект)
- [2. Что JFR умеет сам и чего не умеет](#2-что-jfr-умеет-сам-и-чего-не-умеет)
    - [2.1. Шаги `ApplicationStartup`](#21-шаги-applicationstartup)
    - [2.2. Дырка: колбэки и транзакция](#22-дырка-колбэки-и-транзакция)
    - [2.3. Как дырку закрыли](#23-как-дырку-закрыли)
- [3. Как устроен проект](#3-как-устроен-проект)
    - [3.1. Каталоги](#31-каталоги)
    - [3.2. Какие бины смотрим](#32-какие-бины-смотрим)
    - [3.3. Один endpoint и три клиента](#33-один-endpoint-и-три-клиента)
- [4. Как Spring подтягивает `DataSource`](#4-как-spring-подтягивает-datasource)
- [5. Жизненный цикл `accountService` по шагам](#5-жизненный-цикл-accountservice-по-шагам)
- [6. Транзакция на запросе](#6-транзакция-на-запросе)
- [7. Виртуальные потоки трёх клиентов](#7-виртуальные-потоки-трёх-клиентов)
- [8. Как запускать](#8-как-запускать)
    - [8.1. PostgreSQL](#81-postgresql)
    - [8.2. Приложение](#82-приложение)
    - [8.3. Повторно напечатать запись](#83-повторно-напечатать-запись)
- [9. Как смотреть самому](#9-как-смотреть-самому)
    - [9.1. Консоль `[lifecycle]` и `[tx]`](#91-консоль-lifecycle-и-tx)
    - [9.2. Файл `.jfr` и фильтр](#92-файл-jfr-и-фильтр)
    - [9.3. Java Mission Control](#93-java-mission-control)
- [10. Практическое задание](#10-практическое-задание)

---

## 1. Зачем этот проект

Нужно увидеть не схему из учебника, а живой порядок классов Spring на старте и на HTTP-запросе.

На старте контейнер должен:

1. Разобрать `@Configuration`.
2. Собрать `DataSource` (Hikari) из автоконфигурации.
3. Накатить Flyway.
4. Создать `AccountService`: конструктор, `Aware`, `@PostConstruct`, `afterPropertiesSet`, транзакционный прокси.
5. Отдать контроллеру уже прокси, не сырой объект.

На запросе три виртуальных потока одновременно вызывают `GET /accounts/{id}`. Каждый запрос входит в `@Transactional`, читает PostgreSQL и делает `commit`.

---

## 2. Что JFR умеет сам и чего не умеет

### 2.1. Шаги `ApplicationStartup`

JFR сам Spring не понимает. Spring пишет в запись свои шаги запуска, если в `main` подключить `FlightRecorderApplicationStartup`.

- Источник: https://docs.spring.io/spring-framework/reference/core/beans/context-introduction.html

> The default ApplicationStartup implementation is a no-op variant, for minimal overhead. This means no metrics will be collected during application startup by default. Spring Framework ships with an implementation for tracking startup steps with Java Flight Recorder: FlightRecorderApplicationStartup.

**Перевод:**

> Реализация `ApplicationStartup` по умолчанию ничего не пишет, чтобы не добавлять накладных расходов. Это значит, что при старте метрики сами не собираются. Spring Framework поставляет реализацию для шагов запуска через Java Flight Recorder: `FlightRecorderApplicationStartup`.

В `LifecycleJfrApplication` это выглядит так: сначала открывается запись JFR, потом `setApplicationStartup`, потом `run`. Если включить запись после `refresh`, шаги `instantiate` в файл не попадут.

Шаг `spring.beans.instantiate` помечает создание бина и его зависимостей.

- Источник: https://docs.spring.io/spring-framework/reference/core/appendix/application-startup-steps.html

> `spring.beans.instantiate` — Instantiation of a bean and its dependencies. Tags: `beanName` the name of the bean, `beanType` the type required at the injection point.

**Перевод:**

> `spring.beans.instantiate` — создание бина и его зависимостей. Теги: `beanName` — имя бина, `beanType` — тип, который просили в точке внедрения.

В JFR эти шаги — события `org.springframework.core.metrics.jfr.FlightRecorderStartupEvent`, категория **Spring Application**.

### 2.2. Дырка: колбэки и транзакция

`ApplicationStartup` покрывает фазы контейнера: `refresh`, разбор конфигурационных классов, `instantiate`.

Он **не** выделяет отдельные шаги для:

- `@PostConstruct`;
- `InitializingBean.afterPropertiesSet`;
- `BeanPostProcessor` до и после инициализации;
- появление CGLIB-прокси;
- вход в `@Transactional` и `commit`.

`@PostConstruct` прячется внутри `instantiate` того же бина. Транзакция на запросе к запуску контекста уже не относится, поэтому `FlightRecorderApplicationStartup` её не пишет.

### 2.3. Как дырку закрыли

В запись попадают только выбранные события:

| Событие | Откуда | Зачем |
|---|---|---|
| `FlightRecorderStartupEvent` | Spring | `refresh`, `instantiate`, разбор `@Configuration` |
| `com.example.lifecycle.jfr.BeanStep` | `BeanSteps` и `LifecycleTraceProcessor` | конструктор, `Aware`, BPP, `@PostConstruct`, прокси, destroy |
| `com.example.lifecycle.jfr.TransactionStep` | `AccountService` и `TransactionJfrSynchronization` | вход в метод, `beforeCommit`, `afterCommit` |
| `jdk.VirtualThreadStart` | JVM | потоки `user-1` … `user-3` |

`LifecycleTraceProcessor` — `BeanPostProcessor` с условием: пишет только `DataSource`, Flyway, `JdbcTemplate`, `transactionManager` и бины счетов. Остальные сотни бинов Boot в запись не идут.

Шаблон `src/main/resources/jfr/lifecycle.jfc` описывает тот же узкий набор, если запись включают флагом `-XX:StartFlightRecording:settings=…`, а не из `main`.

- Источник: https://docs.oracle.com/en/java/javase/26/jfapi/flight-recorder-configurations.html

> Specify which configuration to use with the settings command-line option when starting a recording.

**Перевод:**

> Какую конфигурацию использовать, задают параметром `settings` при старте записи.

---

## 3. Как устроен проект

### 3.1. Каталоги

Отдельный Gradle-проект: `lifecycle-jfr` в корне репозитория, рядом с `profiling-study` и `reactive-study`. Курс профилирования не зависит от этого проекта.

| Путь | Роль |
|---|---|
| `src/main/java/com/example/lifecycle` | приложение |
| `src/main/resources/db/migration` | Flyway: схема, таблица `accounts`, три счета |
| `src/main/resources/docker-lifecycle-jfr` | PostgreSQL 16.4, порт **5436** |
| `src/main/resources/jfr/lifecycle.jfc` | узкий шаблон JFR |
| `build/lifecycle.jfr` | файл записи после старта |

Порт 5436 выбран так, чтобы не пересечься с `docker-greeting` :5432, `docker-reactive-study` :5434 и `docker-reactor-workshop` :5435.

### 3.2. Какие бины смотрим

Цепочка зависимостей на старте:

1. `DataSourceAutoConfiguration` / `DataSourceConfiguration$Hikari` собирает бин `dataSource` типа `HikariDataSource`.
2. `FlywayAutoConfiguration` получает этот `DataSource` и накатывает `V0`…`V2`.
3. `JdbcTemplate` берёт тот же `DataSource`.
4. `AccountRepository` берёт `JdbcTemplate`.
5. `AccountService` берёт репозиторий, проходит колбэки, становится CGLIB-прокси из‑за `@Transactional`.
6. `AccountController` получает уже прокси.
7. `JdbcTransactionManager` — бин `transactionManager`.

`DataSourceProbeConfig` сам пул не создаёт. Конструктор принимает готовый `DataSource`. Так видно, что пул пришёл из автоконфигурации, а не из ручного `@Bean`.

### 3.3. Один endpoint и три клиента

Контроллер даёт один метод: `GET /accounts/{id}`.

После `Started LifecycleJfrApplication` бин `ConcurrentAccountRequests` поднимает `Executors.newThreadPerTaskExecutor` на фабрике виртуальных потоков с именами `user-1`, `user-2`, `user-3`. Каждый поток читает свой счёт через HTTP, как обычный клиент. Потом запись выгружается в `build/lifecycle.jfr` и печатается в консоль. Приложение остаётся слушать порт 8086.

Виртуальные потоки Tomcat включает свойство `spring.threads.virtual.enabled`.

- Источник: https://docs.spring.io/spring-boot/reference/features/spring-application.html

> To enable virtual threads, set the `spring.threads.virtual.enabled` property to `true`.

**Перевод:**

> Чтобы включить виртуальные потоки, задайте свойство `spring.threads.virtual.enabled` в `true`.

---

## 4. Как Spring подтягивает `DataSource`

В записи JFR шаг `spring.beans.instantiate` для `dataSource` заканчивается на стеке `FlywayAutoConfiguration$FlywayConfiguration.flyway`.

Значит, первым `DataSource` понадобился Flyway, а не контроллер. Boot уже разобрал `DataSourceAutoConfiguration` и вложенный класс `DataSourceConfiguration$Hikari`. Метод `flyway()` просит уникальный бин типа `DataSource`. Контейнер создаёт Hikari, открывает пул к `localhost:5436`, затем Flyway создаёт схему `lifecycle_jfr` и накатывает миграции.

Порядок в логе `[lifecycle]` это подтверждает:

1. BPP на `dataSource` типа `HikariDataSource`.
2. BPP на `flyway`.
3. BPP на `flywayInitializer` — здесь в логе Flyway пишет `Migrating schema … to version "2 - seed accounts"`.
4. Только потом конструктор `AccountRepository`.

`@PostConstruct` у `AccountService` уже видит строку с `id = 1`. Seed к этому моменту в таблице есть.

---

## 5. Жизненный цикл `accountService` по шагам

События `BEAN` пишутся в момент колбэка. Их порядок — настоящий порядок жизненного цикла, не дерево вложенных `instantiate`.

```plantuml

@startuml
skinparam dpi 140
skinparam sequenceFontSize 18
skinparam sequenceMessageAlign center
autonumber
participant "AbstractAutowireCapableBeanFactory" as F
participant "AccountService" as S
participant "LifecycleTraceProcessor" as B
participant "InitDestroyAnnotationBeanPostProcessor" as I

F -> S: constructor(AccountRepository)
F -> S: setBeanName
F -> S: setApplicationStartup
F -> B: postProcessBeforeInitialization
B -> I: @PostConstruct warmAccountTable
F -> S: afterPropertiesSet
F -> B: postProcessAfterInitialization\n(прокси AccountService$$SpringCGLIB$$0)
@enduml
```

Что происходит по шагам:

1. `constructor` — `ConstructorResolver.autowireConstructor`. В объект уже внедрён `AccountRepository`. Колбэков ещё не было.
2. `setBeanName` — `AbstractAutowireCapableBeanFactory.invokeAwareMethods`.
3. `setApplicationStartup` — `ApplicationContextAwareProcessor`.
4. `postProcessBeforeInitialization` — наш `LifecycleTraceProcessor`, стек идёт из `initializeBean`.
5. `postConstruct` — `InitDestroyAnnotationBeanPostProcessor` вызывает `warmAccountTable`. Seed уже на месте: `seedRowsChecked=1`.
6. `afterPropertiesSet` — `invokeInitMethods` сразу после `@PostConstruct`.
7. `postProcessAfterInitialization` — в `detail` появляется `aopProxy=AccountService$$SpringCGLIB$$0`. Транзакционный советник обернул объект **после** инициализации.

Конструктор контроллера печатает `AccountService type=AccountService$$SpringCGLIB$$0`. В контроллер уходит прокси, не сырой сервис. Поэтому `GET /accounts/{id}` проходит через `TransactionInterceptor`.

При остановке JVM:

1. `preDestroy` — `InitDestroyAnnotationBeanPostProcessor.postProcessBeforeDestruction`.
2. `destroy` — `DisposableBeanAdapter` и `DefaultSingletonBeanRegistry.destroyBean`.

---

## 6. Транзакция на запросе

Три клиента одновременно вызывают `AccountService.findById`. В JFR у каждого:

1. `TX methodEnter` — стек `TransactionInterceptor.invoke` → `TransactionAspectSupport.invokeWithinTransaction` → сам метод. Поток **virtual**.
2. `TX beforeCommit` — `AbstractPlatformTransactionManager.processCommit`, транзакция `readOnly`.
3. `TX afterCommit`.
4. `TX afterCompletion committed`.

Без прокси из шага 7 раздела 5 этого стека не было бы: `TransactionInterceptor` вызывают не вручную, его вешает контейнер на `@Transactional`.

---

## 7. Виртуальные потоки трёх клиентов

`ConcurrentAccountRequests` создаёт фабрику `Thread.ofVirtual().name("user-", 1)` и `Executors.newThreadPerTaskExecutor`.

В записи три события `VIRTUAL start user-1`, `user-2`, `user-3`. Сразу после них — три `TX methodEnter` с `id=1`, `id=2`, `id=3`.

Ответ в консоли:

```text
[demo] user-1  GET /accounts/1  200  {"id":1,"ownerName":"Ann Smith","balance":1000.00}
[demo] user-2  GET /accounts/2  200  {"id":2,"ownerName":"Bob Jones","balance":250.50}
[demo] user-3  GET /accounts/3  200  {"id":3,"ownerName":"Carol Lee","balance":75.00}
```

Стартовые колбэки бина идут на **platform**-потоке (поток запуска Spring). Запрос уже на **virtual**.

---

## 8. Как запускать

### 8.1. PostgreSQL

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr/src/main/resources/docker-lifecycle-jfr
cp .env.example .env
docker compose up -d
docker exec lifecycle-jfr-postgres pg_isready -U app -d lifecycle_jfr
```

База `lifecycle_jfr`, пользователь `app` / `app`, порт хоста **5436**. Таблицы создаёт Flyway при старте приложения, не init-скрипт Docker.

### 8.2. Приложение

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun
```

На Windows без WSL: `gradlew.bat bootRun` из той же папки.

После строки `Started LifecycleJfrApplication` в консоли появятся `[demo]` и блок `=== JFR: жизненный цикл бина ===`. Приложение продолжает слушать `http://127.0.0.1:8086`. Повторить запрос вручную:

```bash

curl http://127.0.0.1:8086/accounts/1
```

Остановка: `Ctrl+C`. При выходе ещё раз пишутся `preDestroy` и `destroy`.

### 8.3. Повторно напечатать запись

Файл уже лежит в `lifecycle-jfr/build/lifecycle.jfr`. Печать без повторного старта:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew printLifecycleJfr
```

Сырой просмотр всех Spring-событий утилитой JDK:

```bash

jfr print --events org.springframework.core.metrics.jfr.FlightRecorderStartupEvent lifecycle-jfr/build/lifecycle.jfr
```

Короткое имя `StartupEvent` ничего не напечатает: `jfr print` ищет полное `@Name`.

---

## 9. Как смотреть самому

### 9.1. Консоль `[lifecycle]` и `[tx]`

Строки `[lifecycle]` идут в момент колбэка, сверху вниз. Их удобно читать во время старта, не открывая файл.

Ищите подряд для `accountService`: `constructor` → `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` → `postConstruct` → `afterPropertiesSet` → `postProcessAfterInitialization` с `aopProxy=`.

Строки `[tx]` появляются только на запросе и должны быть `virtual`.

### 9.2. Файл `.jfr` и фильтр

Печать делит события на четыре группы:

- `STARTUP` — фазы контейнера и `instantiate` нужных бинов.
- `BEAN` — колбэки.
- `VIRTUAL` — только потоки `user-*`.
- `TX` — транзакция `findById`.

У `BEAN` и `TX` под строкой — кадры `org.springframework` и `com.example.lifecycle`. По ним видно класс контейнера: `AbstractAutowireCapableBeanFactory.doCreateBean`, `InitDestroyAnnotationBeanPostProcessor`, `TransactionInterceptor`.

События `STARTUP` с `instantiate` отсортированы по **началу** шага. Внешний бин (`accountController`) начинает создаваться раньше зависимостей, поэтому в блоке `STARTUP` контроллер может стоять выше `dataSource`. Живой порядок колбэков смотрите в блоке `BEAN`: там сначала пул, потом Flyway, потом репозиторий, потом сервис.

Условие записи задано в двух местах:

1. `LifecycleRecording.start` включает перечисленные типы событий и не включает GC, сэмплы CPU, загрузку классов.
2. `LifecycleTraceProcessor` и `PrintLifecycleRecording` отбрасывают служебные бины Boot (health, metrics, properties).

### 9.3. Java Mission Control

Откройте `lifecycle-jfr/build/lifecycle.jfr` в JMC. События Spring лежат в категории **Spring Application**. Свои события — в **Lifecycle Demo**. Если файла мало, в Event Browser включите типы `Bean lifecycle step` и `Account transaction`.

---

## 10. Практическое задание

Запустите приложение по разделу 8 и дождитесь блока `=== JFR: жизненный цикл бина ===`.

По распечатке ответьте на три вопроса. Готовый список из этого документа не переписывайте: найдите строки в **своём** выводе.

1. В блоке `BEAN` для `accountService` выпишите шаги по порядку. Прокси (`AccountService$$SpringCGLIB$$0`) появляется до `@PostConstruct` или после?
2. Найдите `STARTUP  spring.beans.instantiate` для `dataSource`. Какой метод автоконфигурации стоит в стеке как заказчик этого бина?
3. В `application.yml` поставьте `lifecycle.demo.users: 2`, запустите снова. Сколько строк `VIRTUAL start` должно получиться, и какие `id` будут у `TX methodEnter`?

Когда ответите, верните `users: 3`.
