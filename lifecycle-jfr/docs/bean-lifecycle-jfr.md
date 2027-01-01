# Жизненный цикл bean в Spring Boot: трассировка через JFR (Java Flight Recorder)

Документ описывает проект `lifecycle-jfr`. Проект показывает на живом запуске <span style="color:#1A56C4;font-weight:700">Spring Boot</span>, в каком порядке контейнер создаёт <span style="color:#2E7D32;font-weight:700">bean</span>, вызывает <span style="color:#1A56C4;font-weight:700">callbacks</span> (обратные вызовы контейнера), пропускает каждый <span style="color:#2E7D32;font-weight:700">bean</span> через `BeanPostProcessor` и оборачивает часть из них в <span style="color:#7B1FA2;font-weight:700">proxy</span>.

Главный акцент документа — две фазы `BeanPostProcessor`:

- `postProcessBeforeInitialization` — обработка <span style="color:#2E7D32;font-weight:700">bean</span> до методов инициализации;
- `postProcessAfterInitialization` — обработка <span style="color:#2E7D32;font-weight:700">bean</span> после методов инициализации, где работает <span style="color:#7B1FA2;font-weight:700">auto-proxy</span> (автоматическое создание <span style="color:#7B1FA2;font-weight:700">proxy</span>).

Запись событий ведёт <span style="color:#D32F2F;font-weight:700">JDK Flight Recorder</span> (<span style="color:#1A56C4;font-weight:700">JDK</span> — Java Development Kit; <span style="color:#D32F2F;font-weight:700">JFR</span> — Java Flight Recorder). В консоль попадают только шаги нужных <span style="color:#2E7D32;font-weight:700">bean</span>, а не вся <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine).

Стек не реактивный: <span style="color:#1A56C4;font-weight:700">Java</span> 27, <span style="color:#1A56C4;font-weight:700">Spring Boot</span> 4, <span style="color:#1A56C4;font-weight:700">Spring</span> <span style="color:#1A56C4;font-weight:700">MVC</span> (Model-View-Controller, модель — представление — контроллер), <span style="color:#1A56C4;font-weight:700">Flyway</span>, <span style="color:#1A56C4;font-weight:700">PostgreSQL</span>. Данные читаются двумя способами:

- счета — через `JdbcTemplate`: <span style="color:#00897B;font-weight:700">SQL</span> (Structured Query Language) пишет разработчик;
- платежи — через <span style="color:#1A56C4;font-weight:700">Spring Data</span> <span style="color:#00897B;font-weight:700">JPA</span> (Jakarta Persistence Application Programming Interface): реализацию репозитория создаёт <span style="color:#1A56C4;font-weight:700">Spring</span>.

После старта три клиента в виртуальных потоках читают свой счёт и его платежи через <span style="color:#1A56C4;font-weight:700">HTTP</span> (HyperText Transfer Protocol).

К каждой фазе дан пример из рабочего проекта <span style="color:#1A56C4;font-weight:700">Spring Boot</span>. На собеседовании обычно просят именно такой пример: «что в реальном проекте происходит на этой фазе».

---

## Оглавление

- [1. Зачем нужен проект](#1-зачем-нужен-проект)
    - [1.1. Что такое <span style="color:#C2185B;font-weight:700">advisor</span>](#11-что-такое-advisor)
- [2. Что <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) записывает сам и чего не записывает](#2-что-jfr-java-flight-recorder-записывает-сам-и-чего-не-записывает)
    - [2.1. Шаги `ApplicationStartup`](#21-шаги-applicationstartup)
    - [2.2. Что лежит в объекте `FlightRecorderStartupEvent`](#22-что-лежит-в-объекте-flightrecorderstartupevent)
    - [2.3. Какие шаги `ApplicationStartup` не показывает](#23-какие-шаги-applicationstartup-не-показывает)
    - [2.4. Как проект дополняет запись](#24-как-проект-дополняет-запись)
    - [2.5. <span style="color:#1A56C4;font-weight:700">Callback</span> и событие `BeanStep`](#25-callback-и-событие-beanstep)
    - [2.6. <span style="color:#D32F2F;font-weight:700">Pinning</span> виртуального потока](#26-pinning-виртуального-потока)
    - [2.7. Полное имя своего события в `enable()`](#27-полное-имя-своего-события-в-enable)
    - [2.8. Событие `SocketRead`](#28-событие-socketread)
    - [2.9. Событие `SocketWrite`](#29-событие-socketwrite)
    - [2.10. Событие `TLSHandshake`](#210-событие-tlshandshake)
    - [2.11. Установка соединения](#211-установка-соединения)
- [3. Как устроен проект](#3-как-устроен-проект)
    - [3.1. Каталоги](#31-каталоги)
    - [3.2. Слои и пакеты](#32-слои-и-пакеты)
    - [3.3. Какие <span style="color:#2E7D32;font-weight:700">bean</span> наблюдаем](#33-какие-bean-наблюдаем)
    - [3.4. Два <span style="color:#1A56C4;font-weight:700">endpoint</span> и три клиента](#34-два-endpoint-и-три-клиента)
- [4. `JdbcTemplate` и <span style="color:#1A56C4;font-weight:700">Spring Data</span>: как <span style="color:#1A56C4;font-weight:700">Spring</span> создаёт репозиторий](#4-jdbctemplate-и-spring-data-как-spring-создаёт-репозиторий)
    - [4.1. `JdbcAccountRepository`: класс пишет разработчик](#41-jdbcaccountrepository-класс-пишет-разработчик)
    - [4.2. `PaymentRepository`: класс создаёт <span style="color:#1A56C4;font-weight:700">Spring Data</span>](#42-paymentrepository-класс-создаёт-spring-data)
    - [4.3. Сравнение](#43-сравнение)
- [5. Как <span style="color:#1A56C4;font-weight:700">Spring Boot</span> создаёт `DataSource`](#5-как-spring-boot-создаёт-datasource)
- [6. `BeanPostProcessor`: фазы <span style="color:#1A56C4;font-weight:700">before</span> и <span style="color:#1A56C4;font-weight:700">after</span>](#6-beanpostprocessor-фазы-before-и-after)
    - [6.1. Через `BeanPostProcessor` проходит каждый <span style="color:#2E7D32;font-weight:700">bean</span>](#61-через-beanpostprocessor-проходит-каждый-bean)
    - [6.2. Порядок `BeanPostProcessor` в проекте](#62-порядок-beanpostprocessor-в-проекте)
    - [6.3. `postProcessBeforeInitialization`](#63-postprocessbeforeinitialization)
    - [6.4. Инициализация между <span style="color:#1A56C4;font-weight:700">before</span> и <span style="color:#1A56C4;font-weight:700">after</span>](#64-инициализация-между-before-и-after)
    - [6.5. `postProcessAfterInitialization` и <span style="color:#7B1FA2;font-weight:700">auto-proxy</span>](#65-postprocessafterinitialization-и-auto-proxy)
    - [6.6. Что получили <span style="color:#2E7D32;font-weight:700">bean</span> проекта](#66-что-получили-bean-проекта)
- [7. Жизненный цикл `accountServiceImpl` по шагам](#7-жизненный-цикл-accountserviceimpl-по-шагам)
- [8. Примеры из рабочего проекта по фазам](#8-примеры-из-рабочего-проекта-по-фазам)
- [9. Транзакция на запросе](#9-транзакция-на-запросе)
- [10. Виртуальные потоки трёх клиентов](#10-виртуальные-потоки-трёх-клиентов)
- [11. Как запускать](#11-как-запускать)
    - [11.1. <span style="color:#1A56C4;font-weight:700">PostgreSQL</span>](#111-postgresql)
    - [11.2. Приложение](#112-приложение)
    - [11.3. Повторно напечатать запись](#113-повторно-напечатать-запись)
- [12. Как смотреть самому](#12-как-смотреть-самому)
    - [12.1. Консоль: `[lifecycle]`, `[bpp]`, `[proxy]`, <span style="color:#00897B;font-weight:700">SQL</span> (Structured Query Language)](#121-консоль-lifecycle-bpp-proxy-sql-structured-query-language)
    - [12.2. Файл `.jfr` и фильтр](#122-файл-jfr-и-фильтр)
    - [12.3. <span style="color:#D32F2F;font-weight:700">Java Mission Control</span>](#123-java-mission-control)
- [13. Практические задания по шагам](#13-практические-задания-по-шагам)

---

## 1. Зачем нужен проект

Схема жизненного цикла из учебника не показывает, какие классы <span style="color:#1A56C4;font-weight:700">Spring</span> реально участвуют в каждой фазе. Проект нужен, чтобы увидеть этот порядок на живом старте и на <span style="color:#1A56C4;font-weight:700">HTTP</span>-запросе (<span style="color:#1A56C4;font-weight:700">HTTP</span> — HyperText Transfer Protocol).

На старте контейнер выполняет такие действия:

1. Контейнер разбирает классы `@Configuration` и регистрирует `BeanDefinition`. <span style="color:#1A56C4;font-weight:700">Spring Data</span> на этом же этапе находит интерфейс `PaymentRepository` и регистрирует для него `BeanDefinition` с классом `JpaRepositoryFactoryBean`.
2. Автоконфигурация <span style="color:#1A56C4;font-weight:700">Spring Boot</span> создаёт `DataSource` типа `HikariDataSource`.
3. <span style="color:#1A56C4;font-weight:700">Flyway</span> выполняет миграции базы данных.
4. <span style="color:#1A56C4;font-weight:700">Hibernate</span> поднимает `EntityManagerFactory` и сверяет сущность `Payment` с таблицей `payments`.
5. Контейнер создаёт `AccountServiceImpl`: вызывает конструктор, <span style="color:#1A56C4;font-weight:700">callbacks</span> интерфейсов `Aware`, метод с `@PostConstruct`, `afterPropertiesSet()` и в конце оборачивает объект в транзакционный <span style="color:#7B1FA2;font-weight:700">proxy</span>.
6. Контейнер передаёт контроллерам <span style="color:#7B1FA2;font-weight:700">proxy</span> сервисов, а не исходные объекты.

На запросе три виртуальных потока одновременно вызывают `GET /accounts/{id}` и `GET /accounts/{id}/payments`. Каждый запрос проходит через `@Transactional`, читает <span style="color:#1A56C4;font-weight:700">PostgreSQL</span> и завершается `commit`.

![Рисунок 1. Связь запуска Spring Boot, записи JFR (Java Flight Recorder), базы данных PostgreSQL и виртуальных потоков](images/01-project-overview.png)

### 1.1. Что такое advisor

**Сначала задача.** Метод `AccountServiceImpl.findById()` должен выполняться в транзакции. В его коде нет ни открытия транзакции, ни `commit`: метод только читает счёт. 
 - Транзакцией управляет внешний объект — <span style="color:#7B1FA2;font-weight:700">proxy</span>. <span style="color:#7B1FA2;font-weight:700">Proxy</span> — это обёртка над исходным сервисом, которую <span style="color:#1A56C4;font-weight:700">Spring</span> сохраняет в контейнере вместо него.

Чтобы выполнить транзакцию, <span style="color:#7B1FA2;font-weight:700">proxy</span> должен знать две вещи: 
 - к каким методам добавить действие и какое именно действие выполнить. Оба ответа хранит <span style="color:#C2185B;font-weight:700">advisor</span>.

<span style="color:#C2185B;font-weight:700">Advisor</span> (советник) — объект <span style="color:#1A56C4;font-weight:700">Spring</span> <span style="color:#7B1FA2;font-weight:700">AOP</span> (Aspect-Oriented Programming, аспектно-ориентированное программирование), который связывает две части: <span style="color:#C2185B;font-weight:700">pointcut</span> и <span style="color:#C2185B;font-weight:700">advice</span>.

<span style="color:#C2185B;font-weight:700">Pointcut</span> — правило отбора методов. 
 - Он отвечает на вопрос «относится ли это действие к данному методу?». 
 - Для транзакций используется <span style="color:#C2185B;font-weight:700">pointcut</span> `TransactionAttributeSourcePointcut`. 
 - Через `AnnotationTransactionAttributeSource` (объект, который читает настройки транзакций из аннотаций) он ищет аннотацию `@Transactional` на методе, на классе и на интерфейсе. 
 - Если аннотация найдена, метод подходит.

<span style="color:#C2185B;font-weight:700">Advice</span> — действие вокруг вызова метода. 
 - Он отвечает на вопрос «что сделать до и после вызова?». Для транзакций используется <span style="color:#C2185B;font-weight:700">advice</span> `TransactionInterceptor`. 
 - Он открывает транзакцию, вызывает метод исходного сервиса и после успешного возврата выполняет `commit`. 
 - Если метод выбросил `RuntimeException` или `Error`, по умолчанию выполняется `rollback`.

По отдельности эти части не дают нужного результата. 
 - <span style="color:#C2185B;font-weight:700">Pointcut</span> только выбирает методы, а <span style="color:#C2185B;font-weight:700">advice</span> только описывает действие. 
 - <span style="color:#C2185B;font-weight:700">Advisor</span> соединяет их в одну пару: к этим методам применить это действие. 
 - Конфигурация `ProxyTransactionManagementConfiguration` создаёт <span style="color:#C2185B;font-weight:700">advisor</span> `BeanFactoryTransactionAttributeSourceAdvisor` с <span style="color:#C2185B;font-weight:700">pointcut</span> `TransactionAttributeSourcePointcut` и назначает ему в качестве <span style="color:#C2185B;font-weight:700">advice</span> <span style="color:#2E7D32;font-weight:700">bean</span> `TransactionInterceptor`. 
 - <span style="color:#1A56C4;font-weight:700">Spring</span> может добавить этот один <span style="color:#C2185B;font-weight:700">advisor</span> в <span style="color:#7B1FA2;font-weight:700">proxy</span> разных сервисов, например `AccountServiceImpl` и `PaymentServiceImpl`.

![Рисунок 1.1. Advisor: pointcut выбирает методы, advice выполняет действие вокруг вызова](images/01-1-advisor-pointcut-advice.png)

<span style="color:#1A56C4;font-weight:700">Spring</span> использует <span style="color:#C2185B;font-weight:700">advisor</span> в два момента.

**При старте.** 
 - После инициализации <span style="color:#2E7D32;font-weight:700">bean</span> `AnnotationAwareAspectJAutoProxyCreator` проверяет методы класса с помощью <span style="color:#C2185B;font-weight:700">pointcut</span> каждого <span style="color:#C2185B;font-weight:700">advisor</span>. 
 - Это происходит в фазе `postProcessAfterInitialization`. 
 - У `AccountServiceImpl` есть методы с `@Transactional`, поэтому `AnnotationAwareAspectJAutoProxyCreator` оборачивает сервис в <span style="color:#7B1FA2;font-weight:700">proxy</span> `AccountServiceImpl$$SpringCGLIB$$0` и сохраняет в этом <span style="color:#7B1FA2;font-weight:700">proxy</span> найденный <span style="color:#C2185B;font-weight:700">advisor</span>. 
 - Контейнер сохраняет <span style="color:#7B1FA2;font-weight:700">proxy</span>. 
 - Если подходящих <span style="color:#C2185B;font-weight:700">advisors</span> нет, этот `BeanPostProcessor` возвращает исходный <span style="color:#2E7D32;font-weight:700">bean</span>. 
 - Затем <span style="color:#1A56C4;font-weight:700">Spring</span> передаёт <span style="color:#7B1FA2;font-weight:700">proxy</span> сервиса в конструктор `AccountController` как `AccountService`. 
 - Сам `AccountController` остаётся обычным <span style="color:#2E7D32;font-weight:700">bean</span>.


**При вызове.** 
- `AccountController` вызывает `findById()` у <span style="color:#7B1FA2;font-weight:700">proxy</span> сервиса. 
- <span style="color:#7B1FA2;font-weight:700">Proxy</span> проверяет <span style="color:#C2185B;font-weight:700">pointcut</span> сохранённого <span style="color:#C2185B;font-weight:700">advisor</span> для вызванного метода. 
- Если <span style="color:#C2185B;font-weight:700">pointcut</span> подходит, <span style="color:#7B1FA2;font-weight:700">proxy</span> вызывает <span style="color:#C2185B;font-weight:700">advice</span> этого <span style="color:#C2185B;font-weight:700">advisor</span>. 
- `TransactionInterceptor` открывает транзакцию и вызывает `findById()` исходного `AccountServiceImpl`. 
- Когда исходный метод возвращает счёт, `TransactionInterceptor` выполняет `commit`, и <span style="color:#7B1FA2;font-weight:700">proxy</span> возвращает результат контроллеру. 
- Если <span style="color:#C2185B;font-weight:700">pointcut</span> к вызванному методу не подходит, этот <span style="color:#C2185B;font-weight:700">advice</span> не вызывается.

Этим объясняется вывод `[proxy]` для `accountServiceImpl` в разделе 6.6. 
- Там записано `advisor=...BeanFactoryTransactionAttributeSourceAdvisor`, потому что <span style="color:#7B1FA2;font-weight:700">proxy</span> хранит <span style="color:#C2185B;font-weight:700">advisor</span> целиком. 
- `TransactionInterceptor` — только <span style="color:#C2185B;font-weight:700">advice</span> внутри этого <span style="color:#C2185B;font-weight:700">advisor</span>.

Подробнее о том, как <span style="color:#C2185B;font-weight:700">advisor</span> попадает в <span style="color:#7B1FA2;font-weight:700">proxy</span>, рассказано в пункте 6.5.

---

## 2. Что JFR (Java Flight Recorder) записывает сам и чего не записывает

### 2.1. Шаги `ApplicationStartup`

<span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) сам не знает о <span style="color:#1A56C4;font-weight:700">Spring</span>. <span style="color:#1A56C4;font-weight:700">Spring</span> пишет в запись <span style="color:#D32F2F;font-weight:700">JFR</span> свои шаги запуска, если в `main` подключить `FlightRecorderApplicationStartup`.

- Источник: https://docs.spring.io/spring-framework/reference/core/beans/context-introduction.html

> The default ApplicationStartup implementation is a no-op variant, for minimal overhead. This means no metrics will be collected during application startup by default. Spring Framework ships with an implementation for tracking startup steps with Java Flight Recorder: FlightRecorderApplicationStartup.

**Перевод:**

> Реализация `ApplicationStartup` по умолчанию ничего не делает, чтобы не добавлять накладных расходов. Поэтому по умолчанию при старте приложения метрики не собираются. <span style="color:#1A56C4;font-weight:700">Spring Framework</span> поставляет реализацию, которая записывает шаги запуска через <span style="color:#D32F2F;font-weight:700">Java Flight Recorder</span>: `FlightRecorderApplicationStartup`.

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

Сама запись включает событие <span style="color:#1A56C4;font-weight:700">Spring</span>, из которого потом печатают строки `STARTUP`:

```java

recording.enable("org.springframework.core.metrics.jfr.FlightRecorderStartupEvent")
        .withStackTrace();
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/LifecycleRecording.java`.

После старта <span style="color:#2E7D32;font-weight:700">bean</span> `ConcurrentAccountRequests` выгружает `build/lifecycle.jfr` и печатает блок `=== JFR: жизненный цикл бина ===`.

```java

recording.dump(recordingFile);
PrintLifecycleRecording.print(recordingFile);
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/demo/ConcurrentAccountRequests.java`.

Печать берёт поле `name` события и пишет его в консоль с префиксом `STARTUP`:

```java

System.out.println("STARTUP  " + name + (tags.isEmpty() ? "" : "  " + tags));
```

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/PrintLifecycleRecording.java`.

Шаг `spring.beans.instantiate` отмечает создание <span style="color:#2E7D32;font-weight:700">bean</span> и его зависимостей.

- Источник: https://docs.spring.io/spring-framework/reference/core/appendix/application-startup-steps.html

> `spring.beans.instantiate` — Instantiation of a bean and its dependencies. Tags: `beanName` the name of the bean, `beanType` the type required at the injection point.

**Перевод:**

> `spring.beans.instantiate` — создание <span style="color:#2E7D32;font-weight:700">bean</span> и его зависимостей. Теги: `beanName` — имя <span style="color:#2E7D32;font-weight:700">bean</span>, `beanType` — тип, который запрошен в точке внедрения.

В <span style="color:#D32F2F;font-weight:700">JFR</span> эти шаги записаны как события `org.springframework.core.metrics.jfr.FlightRecorderStartupEvent` в категории **Spring Application**. Что лежит внутри объекта и что делает метод `withStackTrace()` — в пункте 2.2.

![Рисунок 2.1. Как ApplicationStartup и FlightRecorderApplicationStartup записывают шаги контейнера в JFR](images/02-1-application-startup-steps.png)

### 2.2. Что лежит в объекте `FlightRecorderStartupEvent`

`FlightRecorderStartupEvent` — класс, который хранит одно событие запуска в конкретный момент. Объект создаёт `FlightRecorderApplicationStartup`. Потом его читает <span style="color:#D32F2F;font-weight:700">Java Flight Recorder</span>.

Метод `Recording.enable()` включает запись объектов этого класса. Без этого вызова такие объекты в файл не попадут. Метод `withStackTrace()` включает трассировку стека для этого события.

Когда <span style="color:#1A56C4;font-weight:700">Spring</span> входит в метод `AbstractApplicationContext.refresh()`, он вызывает `applicationStartup.start("spring.context.refresh")`. `FlightRecorderApplicationStartup` создаёт объект и заполняет поля:

```text

eventId  = 1
parentId = 0
name     = spring.context.refresh
tags     = (пока пусто)
```

`eventId` — номер этого шага. `parentId` — номер шага снаружи. `name` — строка, которую <span style="color:#1A56C4;font-weight:700">Spring</span> сам передал в метод `start()`. Это метка шага, не имя нашего класса.

Затем вызывается метод `begin()`. С этого момента <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) засекает длительность.

Метод `withStackTrace()` говорит <span style="color:#D32F2F;font-weight:700">JFR</span>: к этому событию приложи ещё снимок вызовов в потоке. Без `withStackTrace()` в объекте будут только `eventId`, `parentId`, `name` и `tags`. Со `withStackTrace()` рядом лежит список методов, которые тогда были на стеке. Это не `name` и не `tags`. Это как список методов в исключении: кто кого вызвал.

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

Внутри `refresh` <span style="color:#1A56C4;font-weight:700">Spring</span> открывает вложенный шаг и снова вызывает `start("spring.beans.instantiate")`. У нового объекта родитель — шаг `1`:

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

`name` ставит <span style="color:#1A56C4;font-weight:700">Spring</span>. `tags` тоже ставит <span style="color:#1A56C4;font-weight:700">Spring</span>, через метод `tag()`. Для шага `spring.beans.instantiate` он кладёт имя <span style="color:#2E7D32;font-weight:700">bean</span> и тип. `accountServiceImpl` — пример из этого проекта: в этот момент создаётся именно этот <span style="color:#2E7D32;font-weight:700">bean</span>. Для `dataSource` в `tags` будет другое имя.

Стек у этого события другой: наверху методы создания <span style="color:#2E7D32;font-weight:700">bean</span>, ниже тот же `refresh`.

Когда шаг заканчивается, вызывается метод `end()`, в `tags` дописывают пары ключ=значение, затем метод `commit()`. Готовый объект вместе со стеком читает <span style="color:#D32F2F;font-weight:700">Java Flight Recorder</span> и кладёт его в файл `.jfr`.

![Рисунок 2.2. Структура объекта FlightRecorderStartupEvent и передача тегов в запись JFR](images/02-2-flight-recorder-startup-event.png)

### 2.3. Какие шаги `ApplicationStartup` не показывает

`ApplicationStartup` записывает фазы контейнера: `refresh`, разбор конфигурационных классов и `instantiate`.

<span style="color:#1A56C4;font-weight:700">Spring</span> сам не ставит отдельные шаги на <span style="color:#1A56C4;font-weight:700">callbacks</span> жизненного цикла. Без своего вызова `start` в записи нет таких строк:

- вызов метода с `@PostConstruct`;
- вызов `InitializingBean.afterPropertiesSet()`;
- вызов `postProcessBeforeInitialization` и `postProcessAfterInitialization`;
- момент, когда <span style="color:#2E7D32;font-weight:700">bean</span> становится <span style="color:#7B1FA2;font-weight:700">proxy</span>;
- вход в метод с `@Transactional` и `commit`.

Вызов `@PostConstruct` происходит внутри шага `instantiate` того же <span style="color:#2E7D32;font-weight:700">bean</span>. Транзакция на <span style="color:#1A56C4;font-weight:700">HTTP</span>-запросе (<span style="color:#1A56C4;font-weight:700">HTTP</span> — HyperText Transfer Protocol) к запуску контекста не относится.

Это не запрет увидеть <span style="color:#1A56C4;font-weight:700">callback</span> в том же `FlightRecorderStartupEvent`. Метод `applicationStartup.start("имя")` открывает свой шаг. `FlightRecorderApplicationStartup` кладёт его в ту же запись, что и `spring.context.refresh`. Имя задаёте вы. Префикса `spring.*` у такого шага нет.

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

Полный класс: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/PrintLifecycleRecording.java`.

В консоли это строка:

```text

STARTUP  demo.account-service.post-construct  beanName=accountServiceImpl
```

Тот же вызов `start` можно поставить в `afterPropertiesSet` или в `BeanPostProcessor`. Тогда эти шаги тоже появятся как `STARTUP`. Остальные <span style="color:#1A56C4;font-weight:700">callbacks</span> в этом проекте записаны событиями `BeanStep` и `TransactionStep`. Таблица типов — раздел 2.4. Что такое <span style="color:#1A56C4;font-weight:700">callback</span> и как его включает метод `enable()` — пункт 2.5.

![Рисунок 2.3. Что фиксирует и чего не фиксирует ApplicationStartup в жизненном цикле bean](images/02-3-missing-startup-steps.png)

### 2.4. Как проект дополняет запись

Проект добавляет собственные события <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) и включает только нужные типы событий:

| Событие | Кто пишет | Что показывает |
|---|---|---|
| `FlightRecorderStartupEvent` | <span style="color:#1A56C4;font-weight:700">Spring</span> и `AccountServiceImpl` | `refresh`, `instantiate`, разбор `@Configuration`, свой шаг `demo.account-service.post-construct` |
| `com.example.lifecycle.jfr.BeanStep` | `BeanSteps` и `LifecycleTraceProcessor` | конструктор, `Aware`, `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> и <span style="color:#1A56C4;font-weight:700">after</span>, `@PostConstruct`, <span style="color:#7B1FA2;font-weight:700">proxy</span>, <span style="color:#1A56C4;font-weight:700">destroy</span> |
| `com.example.lifecycle.jfr.TransactionStep` | сервисы `service.impl` и `TransactionJfrSynchronization` | вход в метод, `beforeCommit`, `afterCommit` |
| `jdk.VirtualThreadStart` | <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine) | потоки `user-1` … `user-3` |
| `jdk.VirtualThreadPinned` | <span style="color:#1A56C4;font-weight:700">JVM</span> | виртуальный поток ждал и не смог отцепиться от <span style="color:#1A56C4;font-weight:700">carrier</span>; пункт 2.6 |
| `jdk.SocketRead` | <span style="color:#1A56C4;font-weight:700">JVM</span> | чтение с <span style="color:#1A56C4;font-weight:700">TCP</span>-сокета (<span style="color:#1A56C4;font-weight:700">TCP</span> — Transmission Control Protocol), ожидание ответа <span style="color:#1A56C4;font-weight:700">PostgreSQL</span>; пункт 2.8 |

`LifecycleTraceProcessor` — собственный `BeanPostProcessor` проекта. <span style="color:#1A56C4;font-weight:700">Spring</span> вызывает его для каждого <span style="color:#2E7D32;font-weight:700">bean</span>, но он пишет событие только для инфраструктуры (`DataSource`, <span style="color:#1A56C4;font-weight:700">Flyway</span>, `JdbcTemplate`, `entityManagerFactory`, `transactionManager`) и для <span style="color:#2E7D32;font-weight:700">bean</span> слоёв `web`, `service`, `repository`. Остальные сотни <span style="color:#2E7D32;font-weight:700">bean</span> <span style="color:#1A56C4;font-weight:700">Spring Boot</span> он пропускает без записи.

Шаблон `src/main/resources/jfr/lifecycle.jfc` описывает тот же узкий набор событий. Он нужен, если запись включают флагом `-XX:StartFlightRecording:settings=…`, а не из `main`.

- Источник: https://docs.oracle.com/en/java/javase/26/jfapi/flight-recorder-configurations.html

> Specify which configuration to use with the settings command-line option when starting a recording.

**Перевод:**

> Какую конфигурацию использовать, задают параметром командной строки `settings` при старте записи.

![Рисунок 2.4. Источники событий в файле lifecycle.jfr](images/02-4-custom-jfr-events.png)

### 2.5. Callback и событие `BeanStep`

<span style="color:#1A56C4;font-weight:700">Callback</span> — метод вашего объекта, который вызывает <span style="color:#1A56C4;font-weight:700">Spring</span> в нужный момент жизненного цикла. Вы этот метод у контейнера сами не вызываете.

```java

@PostConstruct
void warmAccountTable() {
```

<span style="color:#1A56C4;font-weight:700">Spring</span> создал объект `AccountServiceImpl`. Затем <span style="color:#1A56C4;font-weight:700">Spring</span> сам вызывает метод `warmAccountTable()`, потому что на нём стоит `@PostConstruct`. Этот вызов и есть <span style="color:#1A56C4;font-weight:700">callback</span>.

```java

BeanSteps.commit(beanName, getClass(), "postConstruct", "seedRowsChecked=" + rows);
```

Пользовательский класс `BeanSteps` в этот момент создаёт объект `BeanStepEvent` и вызывает метод `commit()`. Контейнер события сам в файл ничего не кладёт.

```java

recording.enable("com.example.lifecycle.jfr.BeanStep")
        .withStackTrace();
```

Метод `Recording.enable()` включает запись объектов класса `BeanStepEvent`. Без этого вызова объект создастся, а в файл `.jfr` не попадёт.

Метод `withStackTrace()` включает трассировку стека для этого события. К объекту прилагается список методов <span style="color:#1A56C4;font-weight:700">Java</span>, которые выполнялись, когда объект создали. Результат в записи выглядит так:

```text

BEAN  postConstruct  accountServiceImpl  AccountServiceImpl
         CommonAnnotationBeanPostProcessor.postProcessBeforeInitialization
         AbstractAutowireCapableBeanFactory.initializeBean
```

Наверху стека — метод <span style="color:#1A56C4;font-weight:700">Spring</span>, который вызвал ваш <span style="color:#1A56C4;font-weight:700">callback</span>. Ниже — методы, из которых этот вызов пришёл.

Тот же приём у события `TransactionStep`: метод `enable()` включает запись объектов класса `TransactionStepEvent`, метод `withStackTrace()` кладёт стек вызова метода с `@Transactional`.

Полный класс записи: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/LifecycleRecording.java`.

Полный класс <span style="color:#1A56C4;font-weight:700">callback</span> сервиса: `lifecycle-jfr/src/main/java/com/example/lifecycle/service/impl/AccountServiceImpl.java`.

Как выглядит строка в `enable()` и какие методы из вашего класса из-за этого попадают в файл — пункт 2.7. Как увидеть <span style="color:#D32F2F;font-weight:700">pinning</span> тех же виртуальных потоков — пункт 2.6.

![Рисунок 2.5. Связь callbacks BeanPostProcessor и LifecycleTraceProcessor с событием BeanStep](images/02-5-callback-and-bean-step.png)

### 2.6. Pinning виртуального потока

Клиенты `ConcurrentAccountRequests` работают в виртуальных потоках `user-N`. Обычно виртуальный поток, когда ждёт сеть, отцепляется от <span style="color:#1A56C4;font-weight:700">carrier</span>. Тогда <span style="color:#1A56C4;font-weight:700">carrier</span> может взять другой виртуальный поток.

<span style="color:#D32F2F;font-weight:700">Pinning</span> — другая ситуация. Виртуальный поток ждёт, но отцепиться от <span style="color:#1A56C4;font-weight:700">carrier</span> не может. <span style="color:#1A56C4;font-weight:700">Carrier</span> остаётся занят этим потоком.

<span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine) в этот момент создаёт объект события `jdk.VirtualThreadPinned`. Этот объект потом читает <span style="color:#D32F2F;font-weight:700">Java Flight Recorder</span>.

Запись `new Recording()` создаётся без настроек. Поэтому этот тип нужно включить явно.

```java

recording.enable("jdk.VirtualThreadPinned")
        .withThreshold(Duration.ofMillis(1))
        .withStackTrace();
```

Метод `Recording.enable()` включает запись объектов `jdk.VirtualThreadPinned`. Без этого вызова такие объекты в файл не попадут.

Метод `withThreshold()` задаёт порог. В файл попадёт только <span style="color:#D32F2F;font-weight:700">pinning</span> дольше 1 миллисекунды. Короче 1 миллисекунды <span style="color:#1A56C4;font-weight:700">JVM</span> объект всё равно может создать, <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) его не запишет.

Метод `withStackTrace()` включает трассировку стека для этого события. Трассировка стека — список методов, которые выполнялись, когда объект события создали. По этому списку видно, на каком вызове поток держал <span style="color:#1A56C4;font-weight:700">carrier</span>.

Объекты попадают в файл `.jfr`. Консоль `PrintLifecycleRecording` печатает старт потоков `user-N`, а не <span style="color:#D32F2F;font-weight:700">pinning</span>. <span style="color:#D32F2F;font-weight:700">Pinning</span> смотрят в <span style="color:#D32F2F;font-weight:700">Java Mission Control</span> или командой:

```bash

jfr print --events jdk.VirtualThreadPinned lifecycle-jfr/build/lifecycle.jfr
```

Полный класс записи: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/LifecycleRecording.java`.

![Рисунок 2.6. Поведение виртуального потока при обычном ожидании и при pinning на carrier-потоке](images/02-6-virtual-thread-pinning.png)

### 2.7. Полное имя своего события в `enable()`

Чтобы <span style="color:#1A56C4;font-weight:700">callbacks</span> вашего класса попали в файл `.jfr` вместе со стеком, в записи включают ваш тип события. В метод `Recording.enable()` передают не класс сервиса и не пакет целиком. Передают значение аннотации `@Name` у вашего класса-события. Это полная строка: пакет и короткое имя.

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

Строка `com.example.lifecycle.jfr.BeanStep` совпадает с `@Name`. Класс <span style="color:#1A56C4;font-weight:700">Java</span> при этом называется `BeanStepEvent`. Если передать в `enable()` имя `AccountServiceImpl` или имя `BeanStepEvent`, <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) будет искать другой тип события и ваши объекты в файл не запишет.

Метод `withStackTrace()` включает трассировку стека для этого типа. Тогда у каждого события в файле лежит список методов, которые выполнялись, когда объект создали.

В файл попадает не каждый метод класса подряд. Попадает каждый <span style="color:#1A56C4;font-weight:700">callback</span>, из которого вызвали `BeanSteps.commit()` или запись `TransactionStep`. Модификатор метода для <span style="color:#D32F2F;font-weight:700">JFR</span> не важен: подойдёт и `public`, и `private`. Аннотация сама файл не заполняет.

Метод с `@PostConstruct` попадёт, если из него вызвали `BeanSteps.commit()`. Метод с `@Transactional` попадёт в событие `TransactionStep`, если его записали пользовательские классы `TransactionSteps` и `TransactionJfrSynchronization`. Конструктор и обычный метод — тот же приём: нужен вызов `commit` из этого метода.

Пример из сервиса счетов. Метод `warmAccountTable()` — <span style="color:#1A56C4;font-weight:700">callback</span> с `@PostConstruct`. Из него вызывают `BeanSteps.commit()`. После `enable("com.example.lifecycle.jfr.BeanStep").withStackTrace()` этот вызов лежит в файле вместе со стеком.

Полный класс события: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/BeanStepEvent.java`.

Полный класс записи: `lifecycle-jfr/src/main/java/com/example/lifecycle/jfr/recording/LifecycleRecording.java`.

Как положить в тот же файл чтение и запись <span style="color:#1A56C4;font-weight:700">TCP</span>-сокета (<span style="color:#1A56C4;font-weight:700">TCP</span> — Transmission Control Protocol) — пункты 2.8 и 2.9.

![Рисунок 2.7. Связь аннотации @Name, метода Recording.enable() и утилиты jfr print](images/02-7-event-full-name-enable.png)

### 2.8. Событие `SocketRead`

Если в файл `.jfr` нужно положить ожидание ответа на <span style="color:#1A56C4;font-weight:700">TCP</span>-сокете (<span style="color:#1A56C4;font-weight:700">TCP</span> — Transmission Control Protocol), включают тип `jdk.SocketRead`. В этом проекте это уже сделано в пользовательском классе `LifecycleRecording`.

```java

recording.enable("jdk.SocketRead")
        .withThreshold(Duration.ofMillis(1));
```

Метод `Recording.enable()` включает запись объектов `jdk.SocketRead`. Без этого вызова такие объекты в файл не попадут.

Событие инициирует <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine): поток читает байты с <span style="color:#1A56C4;font-weight:700">TCP</span>-сокета. Этот объект потом читает <span style="color:#D32F2F;font-weight:700">Java Flight Recorder</span>.

Это позволяет увидеть, сколько поток ждал ответ <span style="color:#1A56C4;font-weight:700">PostgreSQL</span>. Клиенты `ConcurrentAccountRequests` читают счёт через <span style="color:#00897B;font-weight:700">JDBC</span> (Java Database Connectivity) и платежи через <span style="color:#00897B;font-weight:700">JPA</span> (Jakarta Persistence Application Programming Interface). Тот же тип <span style="color:#1A56C4;font-weight:700">JVM</span> создаёт, когда <span style="color:#1A56C4;font-weight:700">HTTP</span>-клиент (<span style="color:#1A56C4;font-weight:700">HTTP</span> — HyperText Transfer Protocol) читает ответ <span style="color:#1A56C4;font-weight:700">Tomcat</span>.

Метод `withThreshold()` задаёт порог: в файл попадёт только чтение дольше 1 миллисекунды.

![Рисунок 2.8. Событие jdk.SocketRead при чтении ответа от PostgreSQL и HTTP-сервера](images/02-8-socket-read.png)

### 2.9. Событие `SocketWrite`

Если в файл `.jfr` нужно положить отправку байт на <span style="color:#1A56C4;font-weight:700">TCP</span>-сокет (<span style="color:#1A56C4;font-weight:700">TCP</span> — Transmission Control Protocol), включают тип `jdk.SocketWrite`. В этом проекте этот тип пока не включён.

```java

recording.enable("jdk.SocketWrite")
        .withThreshold(Duration.ofMillis(1));
```

Метод `Recording.enable()` включает запись объектов `jdk.SocketWrite`. Без этого вызова такие объекты в файл не попадут.

Событие инициирует <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine): поток пишет байты в <span style="color:#1A56C4;font-weight:700">TCP</span>-сокет. Этот объект потом читает <span style="color:#D32F2F;font-weight:700">Java Flight Recorder</span>.

Это позволяет увидеть отправку <span style="color:#00897B;font-weight:700">SQL</span> (Structured Query Language) на <span style="color:#1A56C4;font-weight:700">PostgreSQL</span>, не ожидание ответа. Пара к `jdk.SocketRead`: запись — запрос, чтение — ответ.

Метод `withThreshold()` задаёт порог: в файл попадёт только запись дольше 1 миллисекунды.

![Рисунок 2.9. Событие jdk.SocketWrite при отправке SQL-запросов и HTTP-ответов (HTTP — HyperText Transfer Protocol)](images/02-9-socket-write.png)

### 2.10. Событие `TLSHandshake`

Если соединение к базе или к <span style="color:#1A56C4;font-weight:700">HTTP</span> (HyperText Transfer Protocol) идёт по <span style="color:#1A56C4;font-weight:700">TLS</span> (Transport Layer Security), и в файл `.jfr` нужно положить рукопожатие, включают тип `jdk.TLSHandshake`.

```java

recording.enable("jdk.TLSHandshake");
```

Метод `Recording.enable()` включает запись объектов `jdk.TLSHandshake`. Без этого вызова такие объекты в файл не попадут.

Событие инициирует <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine) после успешного <span style="color:#1A56C4;font-weight:700">TLS</span>-рукопожатия. Этот объект потом читает <span style="color:#D32F2F;font-weight:700">Java Flight Recorder</span>.

Это позволяет увидеть, к какому узлу прошло рукопожатие и какой протокол выбрали. В этом проекте <span style="color:#00897B;font-weight:700">JDBC</span> (Java Database Connectivity) к <span style="color:#1A56C4;font-weight:700">PostgreSQL</span> обычно без <span style="color:#1A56C4;font-weight:700">TLS</span>, поэтому в пользовательском классе `LifecycleRecording` этот тип не включают.

![Рисунок 2.10. Событие jdk.TLSHandshake при установке защищённого TLS-соединения](images/02-10-tls-handshake.png)

### 2.11. Установка соединения

Отдельного события <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) на `connect` в <span style="color:#1A56C4;font-weight:700">JDK</span> (Java Development Kit) 27 нет. Строку `jdk.SocketConnect` в `enable()` добавить нельзя: такого типа <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine) не создаёт.

Это позволяет увидеть только уже установленный канал: отправку через `jdk.SocketWrite` и ожидание ответа через `jdk.SocketRead`.

![Рисунок 2.11. TCP-подключение (TCP — Transmission Control Protocol) jdk.SocketConnect и отличие от переиспользования в connection pool](images/02-11-socket-connect.png)

---

## 3. Как устроен проект

### 3.1. Каталоги

`lifecycle-jfr` — отдельный <span style="color:#1A56C4;font-weight:700">Gradle</span>-проект в корне репозитория, рядом с `profiling-study` и `reactive-study`.

| Путь | Назначение |
|---|---|
| `src/main/java/com/example/lifecycle` | код приложения, пакеты по слоям (раздел 3.2) |
| `src/main/resources/application.yml` | настройки; у каждого свойства комментарий, зачем оно нужно |
| `src/main/resources/db/migration` | миграции <span style="color:#1A56C4;font-weight:700">Flyway</span>: `V0`–`V2` — схема и счета, `V3`–`V4` — платежи |
| `src/main/resources/docker-lifecycle-jfr` | <span style="color:#1A56C4;font-weight:700">PostgreSQL</span> 16.4 в <span style="color:#1A56C4;font-weight:700">Docker</span>, порт **5436** |
| `src/main/resources/jfr/lifecycle.jfc` | узкий шаблон <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) |
| `docs/bean-lifecycle-jfr.md` | этот документ |
| `build/lifecycle.jfr` | файл записи после старта |

Порт 5436 выбран так, чтобы не пересекаться с `docker-greeting` (5432), `docker-reactive-study` (5434) и `docker-reactor-workshop` (5435).

![Рисунок 3.1. Структура каталогов проекта и их связи](images/03-1-project-directories.png)

### 3.2. Слои и пакеты

Код разложен по слоям. Каждый слой зависит только от слоя ниже и только через интерфейс.

| Пакет | Что лежит | Пример |
|---|---|---|
| `web` | <span style="color:#1A56C4;font-weight:700">REST</span>-контроллеры (<span style="color:#1A56C4;font-weight:700">REST</span> — Representational State Transfer, передача репрезентативного состояния): принимают <span style="color:#1A56C4;font-weight:700">HTTP</span> (HyperText Transfer Protocol) и отдают <span style="color:#1A56C4;font-weight:700">DTO</span> (Data Transfer Object, объект для передачи данных) | `AccountController`, `PaymentController` |
| `service` | интерфейсы бизнес-операций | `AccountService`, `PaymentService` |
| `service.impl` | реализации с `@Service` и `@Transactional` | `AccountServiceImpl`, `PaymentServiceImpl` |
| `repository` | интерфейсы доступа к данным | `AccountRepository`, `PaymentRepository` |
| `repository.jdbc` | реализация на `JdbcTemplate` | `JdbcAccountRepository` |
| `domain.model` | данные, которые читает `JdbcTemplate` | `Account` (<span style="color:#1A56C4;font-weight:700">record</span>) |
| `domain.entity` | сущности <span style="color:#00897B;font-weight:700">JPA</span> (Jakarta Persistence Application Programming Interface) | `Payment`, `PaymentStatus` |
| `domain.dto` | ответы <span style="color:#1A56C4;font-weight:700">REST</span> | `AccountResponse`, `PaymentResponse`, `AccountPaymentsResponse` |
| `config` | собственная конфигурация | `DataSourceProbeConfig` |
| `jfr`, `demo` | трассировка и демонстрация | `LifecycleTraceProcessor`, `ConcurrentAccountRequests` |

**Почему `Account` — <span style="color:#1A56C4;font-weight:700">record</span>, а `Payment` — класс.** `Account` читает `JdbcTemplate`: `RowMapper` вызывает конструктор <span style="color:#1A56C4;font-weight:700">record</span>. <span style="color:#1A56C4;font-weight:700">Hibernate</span> с `Account` не работает, поэтому <span style="color:#1A56C4;font-weight:700">record</span> подходит.

`Payment` — сущность <span style="color:#00897B;font-weight:700">JPA</span>, и <span style="color:#1A56C4;font-weight:700">record</span> для неё не подходит. Спецификация <span style="color:#00897B;font-weight:700">Jakarta Persistence</span> требует, чтобы класс сущности не был `final` и имел конструктор без аргументов. <span style="color:#1A56C4;font-weight:700">Record</span> всегда `final`, и единственный его конструктор принимает все компоненты. Поэтому у `Payment` обычный класс с конструктором `protected Payment()`.

**Почему <span style="color:#1A56C4;font-weight:700">DTO</span> отдельно от сущности.** В `application.yml` выключен `spring.jpa.open-in-view`. Поэтому соединение с базой закрывается вместе с транзакцией сервиса. Сервис переводит `Payment` в `PaymentResponse` внутри транзакции, а контроллер отдаёт наружу только <span style="color:#1A56C4;font-weight:700">DTO</span>.

**Почему контроллер зависит от интерфейса.** `AccountController` получает `AccountService`, а не `AccountServiceImpl`. <span style="color:#1A56C4;font-weight:700">Spring</span> подставляет туда <span style="color:#7B1FA2;font-weight:700">proxy</span> `AccountServiceImpl$$SpringCGLIB$$0`. Контроллеру не важно, какой это класс и есть ли у него <span style="color:#7B1FA2;font-weight:700">proxy</span>. В тесте контроллера вместо сервиса подставляют заглушку.

![Рисунок 3.2. Слои и пакеты приложения lifecycle-jfr](images/03-2-layers-packages.png)

### 3.3. Какие bean наблюдаем

Цепочка зависимостей на старте:

1. `DataSourceConfiguration$Hikari` из автоконфигурации создаёт <span style="color:#2E7D32;font-weight:700">bean</span> `dataSource` типа `HikariDataSource`.
2. `FlywayAutoConfiguration` получает этот `DataSource` и выполняет миграции `V0`…`V4`.
3. `HibernateJpaConfiguration` создаёт <span style="color:#2E7D32;font-weight:700">bean</span> `entityManagerFactory`. <span style="color:#1A56C4;font-weight:700">Hibernate</span> проверяет, что таблица `payments` совпадает с сущностью `Payment` (`ddl-auto: validate`).
4. <span style="color:#2E7D32;font-weight:700">Bean</span> `jdbcTemplate` получает тот же `DataSource`.
5. `jdbcAccountRepository` получает `JdbcTemplate` и становится <span style="color:#7B1FA2;font-weight:700">proxy</span> из-за `@Repository`.
6. `accountServiceImpl` получает `AccountRepository`, проходит <span style="color:#1A56C4;font-weight:700">callbacks</span> и становится <span style="color:#1A56C4;font-weight:700">CGLIB</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> (<span style="color:#1A56C4;font-weight:700">CGLIB</span> — Code Generation Library) из-за `@Transactional`.
7. `paymentRepository` создаёт `JpaRepositoryFactoryBean`: получается <span style="color:#1A56C4;font-weight:700">JDK</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> (<span style="color:#1A56C4;font-weight:700">JDK</span> — Java Development Kit) над `SimpleJpaRepository`.
8. `paymentServiceImpl` получает `PaymentRepository` и становится <span style="color:#1A56C4;font-weight:700">CGLIB</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> из-за `@Transactional`.
9. `accountController` и `paymentController` получают <span style="color:#7B1FA2;font-weight:700">proxy</span> сервисов.
10. `JpaTransactionManager` регистрируется как <span style="color:#2E7D32;font-weight:700">bean</span> `transactionManager`. Он управляет транзакциями и <span style="color:#00897B;font-weight:700">JPA</span> (Jakarta Persistence Application Programming Interface), и `JdbcTemplate`: оба работают через одно соединение транзакции.

`DataSourceProbeConfig` сам пул соединений не создаёт. Пул собирает автоконфигурация Spring Boot. Метод `@Bean` `dataSourceProbe()` получает готовый `DataSource` параметром и создаёт bean `DataSourceProbe`. Соединение с PostgreSQL конфигурация не открывает.

![Рисунок 3.3. Наблюдаемые bean проекта по слоям](images/03-3-observed-beans.png)

### 3.4. Два endpoint и три клиента

Проект открывает два <span style="color:#1A56C4;font-weight:700">endpoint</span>:

| <span style="color:#1A56C4;font-weight:700">Endpoint</span> | Контроллер | Чем читает базу |
|---|---|---|
| `GET /accounts/{id}` | `AccountController` | `JdbcTemplate` в `JdbcAccountRepository` |
| `GET /accounts/{id}/payments` | `PaymentController` | <span style="color:#1A56C4;font-weight:700">Spring Data</span> <span style="color:#00897B;font-weight:700">JPA</span> (Jakarta Persistence Application Programming Interface) в `PaymentRepository` |

После строки `Started LifecycleJfrApplication` <span style="color:#1A56C4;font-weight:700">Spring Boot</span> вызывает один `ApplicationRunner` — `ConcurrentAccountRequests`.

Отчёты в консоль этот класс не перечисляет сам. В конструктор контейнер передаёт `List<StartupReport>`: все <span style="color:#2E7D32;font-weight:700">bean</span>, которые реализуют интерфейс. Какой ключ у реализации, говорит метод `getKey()`: константа `enum` `StartupReportKey`, не имя <span style="color:#2E7D32;font-weight:700">bean</span>. Порядок печати читается из `application.yml` в список `lifecycle.startup.reports`. <span style="color:#1A56C4;font-weight:700">Spring</span> превращает строки <span style="color:#1A56C4;font-weight:700">yaml</span> (YAML Ain’t Markup Language, формат записи данных) в тот же `enum`. Это видно в консоли: строки `[startup] собран` и `[startup] yaml`.

Новый отчёт: константа в `StartupReportKey`, строка в <span style="color:#1A56C4;font-weight:700">yaml</span> и новый класс. `ConcurrentAccountRequests` не меняют.

Источник: https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired.html

**Цитата:**

> You can also instruct Spring to provide all beans of a particular type from the `ApplicationContext` by adding the `@Autowired` annotation to a field or method that expects an array of that type
>
> The same applies for typed collections

**Перевод:**

> <span style="color:#1A56C4;font-weight:700">Spring</span> можно попросить отдать все <span style="color:#2E7D32;font-weight:700">bean</span> нужного типа из `ApplicationContext`: для этого `@Autowired` ставят на поле или метод, который ждёт массив этого типа.
>
> То же самое действует для типизированных коллекций.

Затем класс создаёт `Executors.newThreadPerTaskExecutor` на фабрике виртуальных потоков с именами `user-1`, `user-2`, `user-3`. Каждый поток запрашивает свой счёт, затем платежи этого счёта. После ответов запись выгружается в `build/lifecycle.jfr` и печатается в консоль.

После этого приложение продолжает слушать порт 8086.

Виртуальные потоки для <span style="color:#1A56C4;font-weight:700">Tomcat</span> включает свойство `spring.threads.virtual.enabled`.

- Источник: https://docs.spring.io/spring-boot/reference/features/spring-application.html

> To enable virtual threads, set the `spring.threads.virtual.enabled` property to `true`.

**Перевод:**

> Чтобы включить виртуальные потоки, задайте свойству `spring.threads.virtual.enabled` значение `true`.

![Рисунок 3.4. Маршрутизация запросов трёх клиентов через два HTTP (HyperText Transfer Protocol) endpoint](images/03-4-endpoints-and-clients.png)

---

## 4. `JdbcTemplate` и Spring Data: как Spring создаёт репозиторий

Оба репозитория в проекте — интерфейсы в пакете `repository`. Разница в том, кто пишет реализацию и когда <span style="color:#1A56C4;font-weight:700">Spring</span> превращает её в <span style="color:#2E7D32;font-weight:700">bean</span>.

![Рисунок 4. Два способа создания репозитория в проекте: JdbcTemplate и Spring Data JPA (Jakarta Persistence Application Programming Interface)](images/04-0-repositories-overview.png)

### 4.1. `JdbcAccountRepository`: класс пишет разработчик

Интерфейс `AccountRepository` объявляет метод `findById(long id)`. Класс `JdbcAccountRepository` реализует его через `JdbcTemplate` и помечен `@Repository`.

<span style="color:#1A56C4;font-weight:700">Javadoc</span> метода показывает запрос так, как его выполняют в консоли <span style="color:#1A56C4;font-weight:700">PostgreSQL</span>:

```sql

select id, owner_name, balance
from lifecycle_jfr.accounts
where id = 1;
```

Как <span style="color:#1A56C4;font-weight:700">Spring</span> создаёт этот <span style="color:#2E7D32;font-weight:700">bean</span>:

1. Сканирование компонентов находит класс `JdbcAccountRepository` с `@Repository` и регистрирует `BeanDefinition` с именем `jdbcAccountRepository`.
2. Контейнер вызывает конструктор и передаёт <span style="color:#2E7D32;font-weight:700">bean</span> `jdbcTemplate`.
3. <span style="color:#2E7D32;font-weight:700">Bean</span> проходит фазы <span style="color:#1A56C4;font-weight:700">before</span> и <span style="color:#1A56C4;font-weight:700">after</span>. В фазе <span style="color:#1A56C4;font-weight:700">after</span> `PersistenceExceptionTranslationPostProcessor` видит `@Repository` и возвращает <span style="color:#1A56C4;font-weight:700">CGLIB</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> (<span style="color:#1A56C4;font-weight:700">CGLIB</span> — Code Generation Library) `JdbcAccountRepository$$SpringCGLIB$$0`.
4. `AccountServiceImpl` получает этот <span style="color:#7B1FA2;font-weight:700">proxy</span> как `AccountRepository`.

<span style="color:#00897B;font-weight:700">SQL</span> (Structured Query Language) в журнале пишет `JdbcTemplate` на уровне `DEBUG`:

```text
DEBUG o.s.jdbc.core.JdbcTemplate - Executing prepared SQL statement [select id, owner_name, balance from accounts where id = ?]
```

![Рисунок 4.1. Создание JdbcAccountRepository и цепочка зависимостей к PostgreSQL](images/04-1-jdbc-account-repository.png)

### 4.2. `PaymentRepository`: класс создаёт Spring Data

`PaymentRepository` наследует `CrudRepository<Payment, Long>`. Класса-реализации в проекте нет.

Интерфейс объявляет два метода с запросами:

1. <span style="color:#00897B;font-weight:700">Derived query</span> (запрос, выведенный из имени метода) `findByAccountIdOrderByCreatedAtDesc`. <span style="color:#1A56C4;font-weight:700">Spring Data</span> разбирает имя: `findBy` — выборка, `AccountId` — условие, `OrderByCreatedAtDesc` — сортировка.
2. **`@Query` на <span style="color:#00897B;font-weight:700">JPQL</span> (Jakarta Persistence Query Language, язык запросов Jakarta Persistence)** `sumAmountByAccountIdAndStatus`. <span style="color:#00897B;font-weight:700">JPQL</span> пишется по именам класса и полей (`Payment`, `accountId`), а <span style="color:#1A56C4;font-weight:700">Hibernate</span> переводит его в <span style="color:#00897B;font-weight:700">SQL</span> (Structured Query Language).

<span style="color:#1A56C4;font-weight:700">Javadoc</span> обоих методов показывает <span style="color:#00897B;font-weight:700">SQL</span> так, как его выполняют в консоли <span style="color:#1A56C4;font-weight:700">PostgreSQL</span>:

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

<span style="color:#1A56C4;font-weight:700">Hibernate</span> пишет сгенерированный <span style="color:#00897B;font-weight:700">SQL</span> в журнал (`org.hibernate.SQL: DEBUG`) с псевдонимом таблицы `p1_0`:

```text
DEBUG org.hibernate.SQL - select p1_0.id,p1_0.account_id,p1_0.amount,p1_0.created_at,p1_0.purpose,p1_0.status from lifecycle_jfr.payments p1_0 where p1_0.account_id=? order by p1_0.created_at desc
DEBUG org.hibernate.SQL - select coalesce(sum(p1_0.amount),0) from lifecycle_jfr.payments p1_0 where p1_0.account_id=? and p1_0.status=?
```

Как <span style="color:#1A56C4;font-weight:700">Spring</span> создаёт этот <span style="color:#2E7D32;font-weight:700">bean</span>:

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

1. На этапе `BeanDefinition` `RepositoryConfigurationDelegate` находит интерфейс `PaymentRepository` и регистрирует <span style="color:#2E7D32;font-weight:700">bean</span> `paymentRepository`. Класс этого <span style="color:#2E7D32;font-weight:700">bean</span> — не интерфейс, а `JpaRepositoryFactoryBean`. В журнале это строка `Found 1 JPA repository interface`.
2. Контейнер создаёт `JpaRepositoryFactoryBean` и пропускает именно его через фазы <span style="color:#1A56C4;font-weight:700">before</span> и <span style="color:#1A56C4;font-weight:700">after</span>.
3. В `afterPropertiesSet()` фабрика разбирает методы интерфейса. Ошибку в имени <span style="color:#00897B;font-weight:700">derived query</span> (например, `findByAcountId`) <span style="color:#1A56C4;font-weight:700">Spring</span> показывает здесь, при старте, а не на первом запросе.
4. Контейнер вызывает `getObject()`. Фабрика возвращает <span style="color:#1A56C4;font-weight:700">JDK</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> (<span style="color:#1A56C4;font-weight:700">JDK</span> — Java Development Kit), который реализует `PaymentRepository`. <span style="color:#1A56C4;font-weight:700">Target</span> этого <span style="color:#7B1FA2;font-weight:700">proxy</span> — `SimpleJpaRepository`: в нём готовые методы `findById`, `save`, `findAll`.
5. Готовый <span style="color:#7B1FA2;font-weight:700">proxy</span> проходит только фазу `postProcessAfterInitialization`. Фазы <span style="color:#1A56C4;font-weight:700">before</span> у объекта из `FactoryBean` нет.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanPostProcessor.html

> In case of a FactoryBean, this callback will be invoked for both the FactoryBean instance and the objects created by the FactoryBean (as of Spring 2.0). The post-processor can decide whether to apply to either the FactoryBean or created objects or both through corresponding bean instanceof FactoryBean checks.

**Перевод:**

> Для `FactoryBean` этот <span style="color:#1A56C4;font-weight:700">callback</span> вызывается и для самого экземпляра `FactoryBean`, и для объектов, которые `FactoryBean` создаёт (начиная со <span style="color:#1A56C4;font-weight:700">Spring</span> 2.0). `BeanPostProcessor` сам решает, применяться ли к `FactoryBean`, к созданным объектам или к обоим, проверяя <span style="color:#2E7D32;font-weight:700">bean</span> через `instanceof` `FactoryBean`.

Журнал `[lifecycle]` подтверждает эти шаги:

```text
[lifecycle] postProcessBeforeInitialization  bean=paymentRepository  type=JpaRepositoryFactoryBean
[lifecycle] postProcessAfterInitialization  bean=paymentRepository  type=JpaRepositoryFactoryBean
[lifecycle] postProcessAfterInitialization  bean=paymentRepository  type=$Proxy172  aopProxy=$Proxy172
```

![Рисунок 4.2. Создание JDK Dynamic Proxy для PaymentRepository через JpaRepositoryFactoryBean](images/04-2-payment-repository.png)

### 4.3. Сравнение

| Вопрос | `JdbcAccountRepository` | `PaymentRepository` |
|---|---|---|
| Кто пишет реализацию | разработчик | <span style="color:#1A56C4;font-weight:700">Spring Data</span> (`SimpleJpaRepository` и разбор методов) |
| Кто пишет <span style="color:#00897B;font-weight:700">SQL</span> (Structured Query Language) | разработчик, в строке | <span style="color:#1A56C4;font-weight:700">Hibernate</span>, из имени метода или <span style="color:#00897B;font-weight:700">JPQL</span> (Jakarta Persistence Query Language, язык запросов Jakarta Persistence) |
| Как появляется <span style="color:#2E7D32;font-weight:700">bean</span> | сканирование `@Repository` | `JpaRepositoryFactoryBean.getObject()` |
| Класс <span style="color:#2E7D32;font-weight:700">bean</span> в контейнере | `JdbcAccountRepository$$SpringCGLIB$$0` | `jdk.proxy2.$Proxy172` |
| Кто создал <span style="color:#7B1FA2;font-weight:700">proxy</span> | `PersistenceExceptionTranslationPostProcessor` в фазе <span style="color:#1A56C4;font-weight:700">after</span> | сама фабрика; `BeanPostProcessor` только добавил <span style="color:#C2185B;font-weight:700">advisor</span> |
| Транзакция | только у сервиса | у методов `CrudRepository` своя (`SimpleJpaRepository` с `@Transactional(readOnly = true)`); внутри сервиса она присоединяется к транзакции сервиса |
| Когда выбирать | сложный <span style="color:#00897B;font-weight:700">SQL</span>, отчёты, массовые операции, полный контроль над запросом | типовой <span style="color:#1A56C4;font-weight:700">CRUD</span> (Create, Read, Update, Delete — создание, чтение, изменение, удаление) и простые выборки по полям |

![Рисунок 4.3. Сравнение ручного JdbcAccountRepository и проксируемого PaymentRepository](images/04-3-repositories-comparison.png)

---

## 5. Как Spring Boot создаёт `DataSource`

В записи <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) шаг `spring.beans.instantiate` для `dataSource` заканчивается на стеке `FlywayAutoConfiguration$FlywayConfiguration.flyway`. Значит, `DataSource` первым запросил <span style="color:#1A56C4;font-weight:700">Flyway</span>, а не контроллер.

К этому моменту <span style="color:#1A56C4;font-weight:700">Spring Boot</span> уже разобрал `DataSourceAutoConfiguration` и вложенный класс `DataSourceConfiguration$Hikari`. Метод `flyway()` запрашивает <span style="color:#2E7D32;font-weight:700">bean</span> типа `DataSource`, и контейнер создаёт объект `HikariDataSource`.

Пул соединений при этом ещё не запущен. <span style="color:#1A56C4;font-weight:700">Spring Boot</span> создаёт `HikariDataSource` конструктором без аргументов, а такой объект запускает пул только при первом вызове `getConnection()`.

- Источник: https://github.com/brettwooldridge/HikariCP/blob/dev/src/main/java/com/zaxxer/hikari/HikariDataSource.java

> The first call to getConnection() starts the pool.

**Перевод:**

> Первый вызов `getConnection()` запускает пул.

В проекте первым соединение запрашивает <span style="color:#1A56C4;font-weight:700">Flyway</span> во время миграций. Журнал `[lifecycle]` показывает этот порядок:

1. `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> и `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">after</span> для `dataSource` типа `HikariDataSource`.
2. `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> и `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">after</span> для `flyway`.
3. `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> для `flywayInitializer`.
4. Строки `HikariPool-1 - Starting...` и миграции <span style="color:#1A56C4;font-weight:700">Flyway</span> до версии `4 - seed payments`.
5. `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">after</span> для `flywayInitializer`.
6. `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> для `entityManagerFactory`, затем запуск <span style="color:#1A56C4;font-weight:700">Hibernate</span> и `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">after</span>.
7. Только после этого конструктор `JdbcAccountRepository`.

Поэтому метод с `@PostConstruct` у `AccountServiceImpl` уже находит в таблице строку с `id = 1`, а <span style="color:#1A56C4;font-weight:700">Hibernate</span> находит таблицу `payments`.

![Рисунок 5. Автоконфигурация DataSource и связь HikariDataSource с потребителями](images/05-datasource-creation.png)

---

## 6. `BeanPostProcessor`: фазы before и after

Этот раздел — главный в документе.

`BeanPostProcessor` — интерфейс контейнера <span style="color:#1A56C4;font-weight:700">Spring</span> с двумя методами. Контейнер вызывает их для каждого созданного <span style="color:#2E7D32;font-weight:700">bean</span>:

- `postProcessBeforeInitialization` — после внедрения зависимостей, но до методов инициализации;
- `postProcessAfterInitialization` — после методов инициализации.

Каждый метод получает <span style="color:#2E7D32;font-weight:700">bean</span> и возвращает объект, который контейнер сохранит дальше. `BeanPostProcessor` может вернуть тот же объект или подменить его другим, например <span style="color:#7B1FA2;font-weight:700">proxy</span>.

<span style="color:#7B1FA2;font-weight:700">Proxy</span> (заместитель) — объект, который стоит перед исходным <span style="color:#2E7D32;font-weight:700">bean</span>. Вызов метода сначала попадает в <span style="color:#7B1FA2;font-weight:700">proxy</span>, и только потом <span style="color:#7B1FA2;font-weight:700">proxy</span> передаёт вызов исходному объекту. Так <span style="color:#1A56C4;font-weight:700">Spring</span> добавляет транзакции, кэш и асинхронный вызов, не меняя код класса.

Ниже показано, как контейнер инициализирует один <span style="color:#2E7D32;font-weight:700">bean</span> в методе `AbstractAutowireCapableBeanFactory.initializeBean`.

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
3. Контейнер по очереди вызывает `postProcessBeforeInitialization` у всех `BeanPostProcessor`. На этом шаге `ApplicationContextAwareProcessor` передаёт <span style="color:#2E7D32;font-weight:700">bean</span> ссылки на контекст, а `CommonAnnotationBeanPostProcessor` вызывает метод с `@PostConstruct`.
4. Контейнер вызывает методы инициализации: `afterPropertiesSet()` и <span style="color:#1A56C4;font-weight:700">custom init-method</span> (собственный метод инициализации, заданный в `@Bean(initMethod = "...")`).
5. Контейнер по очереди вызывает `postProcessAfterInitialization` у всех `BeanPostProcessor`. На этом шаге `BeanPostProcessor` семейства <span style="color:#7B1FA2;font-weight:700">auto-proxy</span> оборачивают <span style="color:#2E7D32;font-weight:700">bean</span> в <span style="color:#7B1FA2;font-weight:700">proxy</span>, если к нему подходит хотя бы один <span style="color:#C2185B;font-weight:700">advisor</span>.
6. Контейнер сохраняет в кэше <span style="color:#1A56C4;font-weight:700">singleton</span> и внедряет в другие <span style="color:#2E7D32;font-weight:700">bean</span> объект, который вернул последний `BeanPostProcessor`. Для `AccountServiceImpl` это <span style="color:#7B1FA2;font-weight:700">proxy</span>.

![Рисунок 6. Фазы postProcessBeforeInitialization, init и postProcessAfterInitialization в жизненном цикле bean](images/06-0-bpp-before-after.png)

### 6.1. Через `BeanPostProcessor` проходит каждый bean

Контейнер не выбирает, какие <span style="color:#2E7D32;font-weight:700">bean</span> передавать в `BeanPostProcessor`. Он передаёт через весь список `BeanPostProcessor` каждый <span style="color:#2E7D32;font-weight:700">bean</span>: прикладной (`accountServiceImpl`) и инфраструктурный (`dataSource`, `flyway`, `jdbcTemplate`, `entityManagerFactory`, `transactionManager`).

Поэтому в журнале `[lifecycle]` видны строки `postProcessBeforeInitialization` и `postProcessAfterInitialization` для `jdbcTemplate`. Эти строки не означают, что `BeanPostProcessor` настраивает `JdbcTemplate`. Они означают только одно: `JdbcTemplate`, как и любой <span style="color:#2E7D32;font-weight:700">bean</span>, прошёл через список `BeanPostProcessor`.

Большинство `BeanPostProcessor` проверяет тип <span style="color:#2E7D32;font-weight:700">bean</span> или его аннотации и возвращает тот же объект. Для `JdbcTemplate` ни один `BeanPostProcessor` ничего не изменил: после фазы <span style="color:#1A56C4;font-weight:700">after</span> в контейнере лежит объект класса `JdbcTemplate`, а не <span style="color:#7B1FA2;font-weight:700">proxy</span>. Вывод `[proxy]` это подтверждает:

```text
[proxy] jdbcTemplate  class=org.springframework.jdbc.core.JdbcTemplate
[proxy]     не AOP-прокси
```

Для `jdbcAccountRepository` результат другой: в фазе <span style="color:#1A56C4;font-weight:700">after</span> `BeanPostProcessor` подменяет объект на <span style="color:#7B1FA2;font-weight:700">proxy</span> (раздел 6.5).

![Рисунок 6.1. Прохождение каждого bean через общий список BeanPostProcessor](images/06-1-every-bean-through-bpp.png)

### 6.2. Порядок `BeanPostProcessor` в проекте

`BeanPostProcessorChain` печатает список `BeanPostProcessor` в том порядке, в котором контейнер их вызывает:

```text
[bpp] 1. org.springframework.context.support.ApplicationContextAwareProcessor
[bpp] 2. org.springframework.boot.web.server.servlet.context.WebApplicationContextServletContextAwareProcessor
[bpp] 3. org.springframework.context.annotation.ConfigurationClassPostProcessor$ImportAwareBeanPostProcessor
[bpp] 4. org.springframework.context.support.PostProcessorRegistrationDelegate$BeanPostProcessorChecker
[bpp] 5. org.springframework.boot.context.properties.ConfigurationPropertiesBindingPostProcessor
[bpp] 6. org.springframework.boot.jdbc.autoconfigure.HikariJdbcConnectionDetailsBeanPostProcessor
[bpp] 7. org.springframework.aop.aspectj.annotation.AnnotationAwareAspectJAutoProxyCreator
[bpp] 8. org.springframework.dao.annotation.PersistenceExceptionTranslationPostProcessor
[bpp] 9. com.example.lifecycle.jfr.bean.LifecycleTraceProcessor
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

**Первый факт: собственный `BeanPostProcessor` вызывается раньше `@PostConstruct`.** `LifecycleTraceProcessor` стоит девятым, а `CommonAnnotationBeanPostProcessor` — восемнадцатым. `CommonAnnotationBeanPostProcessor` реализует `MergedBeanDefinitionPostProcessor`, и при регистрации <span style="color:#1A56C4;font-weight:700">Spring</span> переносит такие внутренние `BeanPostProcessor` в конец списка. Туда же попал `PersistenceAnnotationBeanPostProcessor` (17): он внедряет `EntityManager` в поля с `@PersistenceContext`.

- Источник: https://github.com/spring-projects/spring-framework/blob/main/spring-context/src/main/java/org/springframework/context/support/PostProcessorRegistrationDelegate.java

> Finally, re-register all internal BeanPostProcessors.

**Перевод:**

> Наконец, повторно зарегистрировать все внутренние `BeanPostProcessor`.

**Второй факт: собственный `BeanPostProcessor` в фазе <span style="color:#1A56C4;font-weight:700">after</span> получает уже <span style="color:#7B1FA2;font-weight:700">proxy</span>.** `AnnotationAwareAspectJAutoProxyCreator` (7) и `PersistenceExceptionTranslationPostProcessor` (8) реализуют `Ordered`, а `LifecycleTraceProcessor` не реализует. <span style="color:#1A56C4;font-weight:700">Spring</span> вызывает `BeanPostProcessor` с `Ordered` раньше `BeanPostProcessor` без порядка. Поэтому `LifecycleTraceProcessor` видит класс `AccountServiceImpl$$SpringCGLIB$$0`, а не `AccountServiceImpl`.

**Третий факт: какой <span style="color:#7B1FA2;font-weight:700">auto-proxy</span> <span style="color:#1A56C4;font-weight:700">creator</span> стоит седьмым, зависит от <span style="color:#1A56C4;font-weight:700">classpath</span>.** Пока в проекте не было <span style="color:#1A56C4;font-weight:700">Spring Data</span> <span style="color:#00897B;font-weight:700">JPA</span> (Jakarta Persistence Application Programming Interface), на месте 7 стоял `InfrastructureAdvisorAutoProxyCreator`. Зависимость `spring-data-jpa` приносит библиотеку `aspectjweaver`. Автоконфигурация <span style="color:#7B1FA2;font-weight:700">AOP</span> (Aspect-Oriented Programming, аспектно-ориентированное программирование) <span style="color:#1A56C4;font-weight:700">Spring Boot</span> видит <span style="color:#1A56C4;font-weight:700">AspectJ</span> на <span style="color:#1A56C4;font-weight:700">classpath</span> и регистрирует `AnnotationAwareAspectJAutoProxyCreator`. Он учитывает и инфраструктурные <span style="color:#C2185B;font-weight:700">advisors</span> (`@Transactional`), и аспекты `@Aspect` приложения.

![Рисунок 6.2. Порядок выполнения BeanPostProcessor в проекте lifecycle-jfr](images/06-2-bpp-order.png)

### 6.3. `postProcessBeforeInitialization`

**Когда вызывается.** Контейнер вызывает этот метод после внедрения зависимостей и после <span style="color:#1A56C4;font-weight:700">callbacks</span> `BeanNameAware`, `BeanClassLoaderAware`, `BeanFactoryAware`. Методы инициализации ещё не выполнены, <span style="color:#7B1FA2;font-weight:700">proxy</span> ещё нет.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanPostProcessor.html

> Apply this BeanPostProcessor to the given new bean instance before any bean initialization callbacks (like InitializingBean's afterPropertiesSet or a custom init-method). The bean will already be populated with property values.

**Перевод:**

> Применить этот `BeanPostProcessor` к новому экземпляру <span style="color:#2E7D32;font-weight:700">bean</span> до любых <span style="color:#1A56C4;font-weight:700">callbacks</span> инициализации (например, `afterPropertiesSet` из `InitializingBean` или <span style="color:#1A56C4;font-weight:700">custom init-method</span>). К этому моменту <span style="color:#2E7D32;font-weight:700">bean</span> уже заполнен значениями свойств.

**Кто работает в этой фазе:**

| `BeanPostProcessor` | Что делает в фазе <span style="color:#1A56C4;font-weight:700">before</span> |
|---|---|
| `ApplicationContextAwareProcessor` | вызывает `setEnvironment()`, `setApplicationStartup()`, `setApplicationContext()` и другие методы `Aware` уровня контекста |
| `ConfigurationPropertiesBindingPostProcessor` | заполняет классы с `@ConfigurationProperties` значениями из `application.yml` |
| `CommonAnnotationBeanPostProcessor` | вызывает метод с `@PostConstruct` |
| собственный `BeanPostProcessor` приложения | проверяет <span style="color:#2E7D32;font-weight:700">bean</span> или заполняет служебные поля |

**Что видно в проекте.** Для `accountServiceImpl` журнал показывает такой порядок: `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` собственного `BeanPostProcessor` → `postConstruct`. Метод `setApplicationStartup` вызывает `ApplicationContextAwareProcessor` (`BeanPostProcessor` номер 1), а `@PostConstruct` вызывает `CommonAnnotationBeanPostProcessor` (`BeanPostProcessor` номер 18).

**Пример из рабочего проекта.** В платёжном сервисе есть класс `PaymentGatewayProperties` с `@ConfigurationProperties("payment.gateway")` и `@Validated`. В фазе <span style="color:#1A56C4;font-weight:700">before</span> `ConfigurationPropertiesBindingPostProcessor` заполняет поля `url` и `timeout` из `application.yml` и проверяет их (проверку выполняет <span style="color:#2E7D32;font-weight:700">Bean</span> <span style="color:#1A56C4;font-weight:700">Validation</span> из `spring-boot-starter-validation`). Если `payment.gateway.url` не задан, приложение не стартует. Ошибку видно сразу при развёртывании, а не на первом платеже.

![Рисунок 6.3. Цепочка вызовов на фазе postProcessBeforeInitialization](images/06-3-before-initialization.png)

### 6.4. Инициализация между before и after

Между двумя фазами `BeanPostProcessor` контейнер вызывает методы инициализации <span style="color:#2E7D32;font-weight:700">bean</span>: сначала `afterPropertiesSet()` из `InitializingBean`, затем <span style="color:#1A56C4;font-weight:700">custom init-method</span>.

В проекте это видно на трёх инфраструктурных <span style="color:#2E7D32;font-weight:700">bean</span>:

1. `jdbcTemplate`. Класс `JdbcTemplate` наследует `JdbcAccessor`, а `JdbcAccessor` реализует `InitializingBean`. В `afterPropertiesSet()` он заранее создаёт `SQLExceptionTranslator`, но только при `lazyInit = false`. По умолчанию `lazyInit = true`, поэтому транслятор появится при первом `SQLException`.
2. `flywayInitializer`. Класс `FlywayMigrationInitializer` реализует `InitializingBean`. В его `afterPropertiesSet()` <span style="color:#1A56C4;font-weight:700">Flyway</span> выполняет миграции. Поэтому строки миграций в журнале стоят между `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> и `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">after</span> этого <span style="color:#2E7D32;font-weight:700">bean</span>.
3. `entityManagerFactory`. Класс `LocalContainerEntityManagerFactoryBean` в `afterPropertiesSet()` поднимает <span style="color:#1A56C4;font-weight:700">Hibernate</span>. Поэтому строки `HHH...` и `Initialized JPA EntityManagerFactory` стоят между `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> и `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">after</span> этого <span style="color:#2E7D32;font-weight:700">bean</span>.

- Источник: https://docs.spring.io/spring-boot/api/java/org/springframework/boot/flyway/autoconfigure/FlywayMigrationInitializer.html

> InitializingBean used to trigger Flyway migration through the FlywayMigrationStrategy.

**Перевод:**

> `InitializingBean`, который запускает миграцию <span style="color:#1A56C4;font-weight:700">Flyway</span> через `FlywayMigrationStrategy`.

**Пример из рабочего проекта.** В `afterPropertiesSet()` у `entityManagerFactory` <span style="color:#1A56C4;font-weight:700">Hibernate</span> читает классы `@Entity`, строит метамодель и проверяет схему (`ddl-auto: validate`). Если в таблице `orders` нет колонки `status`, приложение падает на этом шаге, ещё до приёма запросов. В `lifecycle-jfr` так проверяется таблица `payments`.

![Рисунок 6.4. Порядок вызовов инициализации bean: @PostConstruct, afterPropertiesSet и initMethod](images/06-4-init-between-before-after.png)

### 6.5. `postProcessAfterInitialization` и auto-proxy

**Когда вызывается.** Контейнер вызывает этот метод после всех методов инициализации. <span style="color:#2E7D32;font-weight:700">Bean</span> полностью готов, поэтому именно здесь `BeanPostProcessor` оборачивают его в <span style="color:#7B1FA2;font-weight:700">proxy</span>.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanPostProcessor.html

> Typically, post-processors that populate beans via marker interfaces or the like will implement postProcessBeforeInitialization(Object, String), while post-processors that wrap beans with proxies will normally implement postProcessAfterInitialization(Object, String).

**Перевод:**

> Как правило, `BeanPostProcessor`, которые заполняют <span style="color:#2E7D32;font-weight:700">bean</span> через интерфейсы-маркеры и подобные механизмы, реализуют `postProcessBeforeInitialization`(`Object`, `String`), а `BeanPostProcessor`, которые оборачивают <span style="color:#2E7D32;font-weight:700">bean</span> в <span style="color:#7B1FA2;font-weight:700">proxy</span>, обычно реализуют `postProcessAfterInitialization`(`Object`, `String`).

**Что такое <span style="color:#7B1FA2;font-weight:700">auto-proxy</span>.** <span style="color:#7B1FA2;font-weight:700">Auto-proxy</span> (автоматическое создание <span style="color:#7B1FA2;font-weight:700">proxy</span>) — механизм, в котором `BeanPostProcessor` сам решает, нужен ли <span style="color:#2E7D32;font-weight:700">bean</span> <span style="color:#7B1FA2;font-weight:700">proxy</span>. Решение строится на <span style="color:#C2185B;font-weight:700">advisors</span>.

<span style="color:#C2185B;font-weight:700">Advisor</span> — объект <span style="color:#1A56C4;font-weight:700">Spring</span> <span style="color:#7B1FA2;font-weight:700">AOP</span> (Aspect-Oriented Programming, аспектно-ориентированное программирование) из двух частей. Простыми словами это правило на <span style="color:#7B1FA2;font-weight:700">proxy</span>. Коротко — пункт 1.1.

- <span style="color:#C2185B;font-weight:700">pointcut</span> — какие классы и методы подходят, например методы с `@Transactional`;
- <span style="color:#C2185B;font-weight:700">advice</span> — код, который выполняется вокруг подходящего метода, например `TransactionInterceptor` открывает и завершает транзакцию.

Для каждого <span style="color:#2E7D32;font-weight:700">bean</span> `BeanPostProcessor` семейства <span style="color:#7B1FA2;font-weight:700">auto-proxy</span> ищет <span style="color:#C2185B;font-weight:700">advisors</span>, чей <span style="color:#C2185B;font-weight:700">pointcut</span> подходит к классу <span style="color:#2E7D32;font-weight:700">bean</span>. Если такие <span style="color:#C2185B;font-weight:700">advisors</span> есть, `BeanPostProcessor` возвращает <span style="color:#7B1FA2;font-weight:700">proxy</span>. Если нет, `BeanPostProcessor` возвращает исходный объект.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/aop/framework/autoproxy/AbstractAutoProxyCreator.html

> BeanPostProcessor implementation that wraps each eligible bean with an AOP proxy, delegating to specified interceptors before invoking the bean itself.

**Перевод:**

> Реализация `BeanPostProcessor`, которая оборачивает каждый подходящий <span style="color:#2E7D32;font-weight:700">bean</span> в <span style="color:#7B1FA2;font-weight:700">AOP</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> и перед вызовом самого <span style="color:#2E7D32;font-weight:700">bean</span> передаёт управление заданным перехватчикам.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/aop/framework/autoproxy/AbstractAdvisorAutoProxyCreator.html

> Generic auto proxy creator that builds AOP proxies for specific beans based on detected Advisors for each bean.

**Перевод:**

> Общий создатель <span style="color:#7B1FA2;font-weight:700">auto-proxy</span>, который строит <span style="color:#7B1FA2;font-weight:700">AOP</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> для конкретных <span style="color:#2E7D32;font-weight:700">bean</span> на основе <span style="color:#C2185B;font-weight:700">advisors</span>, найденных для каждого <span style="color:#2E7D32;font-weight:700">bean</span>.

**Какие `BeanPostProcessor` создают <span style="color:#7B1FA2;font-weight:700">proxy</span> в проекте.** В проекте <span style="color:#7B1FA2;font-weight:700">proxy</span> создают два разных `BeanPostProcessor`:

1. `AnnotationAwareAspectJAutoProxyCreator` оборачивает `AccountServiceImpl` и `PaymentServiceImpl`. У каждого <span style="color:#7B1FA2;font-weight:700">proxy</span> один <span style="color:#C2185B;font-weight:700">advisor</span> — `BeanFactoryTransactionAttributeSourceAdvisor`, его <span style="color:#C2185B;font-weight:700">advice</span> — `TransactionInterceptor`. Почему здесь именно этот `BeanPostProcessor`, объясняет третий факт раздела 6.2.
2. `PersistenceExceptionTranslationPostProcessor` оборачивает `JdbcAccountRepository`, потому что класс помечен `@Repository`. У <span style="color:#7B1FA2;font-weight:700">proxy</span> <span style="color:#C2185B;font-weight:700">advisor</span> `PersistenceExceptionTranslationAdvisor`: он переводит исключения доступа к данным в иерархию `DataAccessException`. Транзакцию этот <span style="color:#7B1FA2;font-weight:700">proxy</span> не открывает.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/dao/annotation/PersistenceExceptionTranslationPostProcessor.html

> Bean post-processor that automatically applies persistence exception translation to any bean marked with Spring's @Repository annotation, adding a corresponding PersistenceExceptionTranslationAdvisor to the exposed proxy (either an existing AOP proxy or a newly generated proxy that implements all of the target's interfaces).

**Перевод:**

> `BeanPostProcessor`, который автоматически применяет трансляцию исключений персистентности к каждому <span style="color:#2E7D32;font-weight:700">bean</span> с аннотацией <span style="color:#1A56C4;font-weight:700">Spring</span> `@Repository`. Он добавляет соответствующий `PersistenceExceptionTranslationAdvisor` к открытому наружу <span style="color:#7B1FA2;font-weight:700">proxy</span>: к уже существующему <span style="color:#7B1FA2;font-weight:700">AOP</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> или к новому <span style="color:#7B1FA2;font-weight:700">proxy</span>, который реализует все интерфейсы целевого объекта.

Цитата описывает оба случая, и в проекте видны оба. Для `JdbcAccountRepository` `BeanPostProcessor` создаёт новый <span style="color:#7B1FA2;font-weight:700">proxy</span>. Для `paymentRepository` <span style="color:#7B1FA2;font-weight:700">proxy</span> уже создал `JpaRepositoryFactoryBean`, и `BeanPostProcessor` только добавляет в него свой <span style="color:#C2185B;font-weight:700">advisor</span>.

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

Строки с <span style="color:#C2185B;font-weight:700">advisors</span> у `paymentRepository` здесь сокращены: в консоли имена классов полные.

**Почему у сервисов <span style="color:#1A56C4;font-weight:700">CGLIB</span> (Code Generation Library), а у `paymentRepository` <span style="color:#1A56C4;font-weight:700">JDK</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> (<span style="color:#1A56C4;font-weight:700">JDK</span> — Java Development Kit).** `AccountServiceImpl` реализует интерфейс `AccountService`, но <span style="color:#1A56C4;font-weight:700">Spring Boot</span> по умолчанию создаёт <span style="color:#7B1FA2;font-weight:700">proxy</span> классов (`spring.aop.proxy-target-class=true`). Поэтому <span style="color:#7B1FA2;font-weight:700">proxy</span> сервиса — подкласс <span style="color:#1A56C4;font-weight:700">CGLIB</span> с суффиксом `$$SpringCGLIB$$0`. `paymentRepository` строит не <span style="color:#7B1FA2;font-weight:700">auto-proxy</span> <span style="color:#1A56C4;font-weight:700">creator</span>, а фабрика <span style="color:#1A56C4;font-weight:700">Spring Data</span>. Она создаёт <span style="color:#1A56C4;font-weight:700">JDK</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> по интерфейсу `PaymentRepository`, потому что класса для наследования у репозитория нет.

**Что делают <span style="color:#C2185B;font-weight:700">advisors</span> `paymentRepository`.** `QueryExecutorMethodInterceptor` выполняет <span style="color:#00897B;font-weight:700">derived query</span> и `@Query`. `ImplementationMethodExecutionInterceptor` передаёт `findById` и `save` в `SimpleJpaRepository`. `TransactionInterceptor` открывает транзакцию методов `CrudRepository`, если вызывающий код её ещё не открыл.

**Пример из рабочего проекта.** В сервисе заказов `OrderService.placeOrder()` помечен `@Transactional`. В фазе <span style="color:#1A56C4;font-weight:700">after</span> <span style="color:#7B1FA2;font-weight:700">auto-proxy</span> <span style="color:#1A56C4;font-weight:700">creator</span> оборачивает `OrderService` в <span style="color:#7B1FA2;font-weight:700">proxy</span>, и `OrderController` получает этот <span style="color:#7B1FA2;font-weight:700">proxy</span>. Когда `placeOrder()` сохраняет заказ и затем бросает `PaymentDeclinedException` (наследник `RuntimeException`), <span style="color:#7B1FA2;font-weight:700">proxy</span> откатывает транзакцию, и строка заказа в базе не остаётся.

**Пример из рабочего проекта для `@Repository`.** Класс `CustomerDao` с `@Repository` работает с `EntityManager` напрямую. При дубликате <span style="color:#1A56C4;font-weight:700">email</span> <span style="color:#1A56C4;font-weight:700">Hibernate</span> бросает `ConstraintViolationException`. <span style="color:#7B1FA2;font-weight:700">Proxy</span> от `PersistenceExceptionTranslationPostProcessor` переводит его в `DataIntegrityViolationException`. `@RestControllerAdvice` ловит `DataIntegrityViolationException` и возвращает <span style="color:#1A56C4;font-weight:700">HTTP</span> (HyperText Transfer Protocol) 409, не завися от <span style="color:#1A56C4;font-weight:700">Hibernate</span>.

В `JdbcAccountRepository` этот перевод почти не заметен: `JdbcTemplate` сам переводит `SQLException` в `DataAccessException`. <span style="color:#7B1FA2;font-weight:700">Proxy</span> всё равно создаётся, потому что решение принимает аннотация `@Repository`, а не код внутри класса.

![Рисунок 6.5. Цепочка postProcessAfterInitialization и оборачивание bean в AOP proxy](images/06-5-after-initialization-autoproxy.png)

### 6.6. Что получили bean проекта

| <span style="color:#2E7D32;font-weight:700">Bean</span> | Что сделали `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">before</span> | Инициализация между фазами | Что сделали `BeanPostProcessor` <span style="color:#1A56C4;font-weight:700">after</span> | Что лежит в контейнере |
|---|---|---|---|---|
| `dataSource` | ничего не изменили | — | ничего не изменили | `HikariDataSource`, пул ещё не запущен |
| `flywayInitializer` | ничего не изменили | `afterPropertiesSet()` выполняет миграции | ничего не изменили | `FlywayMigrationInitializer` |
| `entityManagerFactory` | ничего не изменили | `afterPropertiesSet()` поднимает <span style="color:#1A56C4;font-weight:700">Hibernate</span> | ничего не изменили | `EntityManagerFactory` (<span style="color:#1A56C4;font-weight:700">JDK</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> (<span style="color:#1A56C4;font-weight:700">JDK</span> — Java Development Kit), его возвращает `getObject()` фабрики) |
| `jdbcTemplate` | ничего не изменили | `afterPropertiesSet()` из `JdbcAccessor` | ничего не изменили: ни один <span style="color:#C2185B;font-weight:700">advisor</span> не подошёл | `JdbcTemplate` |
| `jdbcAccountRepository` | ничего не изменили | — | `PersistenceExceptionTranslationPostProcessor` создал <span style="color:#7B1FA2;font-weight:700">proxy</span> | `JdbcAccountRepository$$SpringCGLIB$$0` |
| `accountServiceImpl` | `setApplicationStartup()`, затем `@PostConstruct` | `afterPropertiesSet()` | `AnnotationAwareAspectJAutoProxyCreator` создал <span style="color:#7B1FA2;font-weight:700">proxy</span> | `AccountServiceImpl$$SpringCGLIB$$0` |
| `paymentRepository` | обработали `JpaRepositoryFactoryBean` | разбор методов интерфейса | <span style="color:#7B1FA2;font-weight:700">proxy</span> создала фабрика, `BeanPostProcessor` добавил <span style="color:#C2185B;font-weight:700">advisor</span> | `jdk.proxy2.$Proxy172` |
| `paymentServiceImpl` | ничего не изменили | — | `AnnotationAwareAspectJAutoProxyCreator` создал <span style="color:#7B1FA2;font-weight:700">proxy</span> | `PaymentServiceImpl$$SpringCGLIB$$0` |
| `dataSourceProbeConfig` | ничего не изменили | — | ничего не изменили | `DataSourceProbeConfig$$SpringCGLIB$$0` |

У `dataSourceProbeConfig` класс <span style="color:#1A56C4;font-weight:700">CGLIB</span> (Code Generation Library) появился раньше всех `BeanPostProcessor`. `ConfigurationClassPostProcessor` ещё на этапе `BeanDefinition` заменяет класс `@Configuration` подклассом <span style="color:#1A56C4;font-weight:700">CGLIB</span>, поэтому конструктор уже вызывается у подкласса. Это не <span style="color:#7B1FA2;font-weight:700">AOP</span>-<span style="color:#7B1FA2;font-weight:700">proxy</span> (<span style="color:#7B1FA2;font-weight:700">AOP</span> — Aspect-Oriented Programming, аспектно-ориентированное программирование): у объекта нет <span style="color:#C2185B;font-weight:700">advisors</span>, и журнал помечает его как `configurationSubclass=`, а не `aopProxy=`.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/ConfigurationClassPostProcessor.html

> Prepare the Configuration classes for servicing bean requests at runtime by replacing them with CGLIB-enhanced subclasses.

**Перевод:**

> Подготовить классы `Configuration` к обслуживанию запросов <span style="color:#2E7D32;font-weight:700">bean</span> во время работы, заменив их подклассами, расширенными через <span style="color:#1A56C4;font-weight:700">CGLIB</span>.

![Рисунок 6.6. Итог прохождения bean проекта через BeanPostProcessor и auto-proxy](images/06-6-project-beans-result.png)

---

## 7. Жизненный цикл `accountServiceImpl` по шагам

События `BEAN` записываются в момент <span style="color:#1A56C4;font-weight:700">callback</span>. Поэтому их порядок совпадает с настоящим порядком жизненного цикла.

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

1. **Конструктор.** `ConstructorResolver.autowireConstructor` вызывает конструктор и передаёт `AccountRepository`. Журнал пишет тип зависимости: `JdbcAccountRepository$$SpringCGLIB$$0`. Репозиторий уже прошёл свой жизненный цикл и стал <span style="color:#7B1FA2;font-weight:700">proxy</span>, а <span style="color:#1A56C4;font-weight:700">callbacks</span> сервиса ещё не вызывались.
2. `setBeanName`. Метод `AbstractAutowireCapableBeanFactory.invokeAwareMethods` передаёт <span style="color:#2E7D32;font-weight:700">bean</span> его имя `accountServiceImpl`.
3. `setApplicationStartup`. `ApplicationContextAwareProcessor` в фазе <span style="color:#1A56C4;font-weight:700">before</span> передаёт объект `ApplicationStartup`.
4. **`postProcessBeforeInitialization` собственного `BeanPostProcessor`.** `LifecycleTraceProcessor` записывает событие. `@PostConstruct` ещё не вызван.
5. `@PostConstruct`. `CommonAnnotationBeanPostProcessor` вызывает `warmAccountTable`. Метод читает счёт с `id = 1` и пишет `seedRowsChecked=1`. В журнале перед этой строкой стоит <span style="color:#00897B;font-weight:700">SQL</span> (Structured Query Language) от `JdbcTemplate`.
6. `afterPropertiesSet`. Метод `invokeInitMethods` вызывает его сразу после фазы <span style="color:#1A56C4;font-weight:700">before</span>.
7. `postProcessAfterInitialization`. `AnnotationAwareAspectJAutoProxyCreator` возвращает <span style="color:#7B1FA2;font-weight:700">proxy</span>. Собственный `BeanPostProcessor` уже получает <span style="color:#7B1FA2;font-weight:700">proxy</span> и пишет `aopProxy=AccountServiceImpl$$SpringCGLIB$$0`.

Конструктор контроллера печатает `AccountService type=AccountServiceImpl$$SpringCGLIB$$0`. Контроллер получил <span style="color:#7B1FA2;font-weight:700">proxy</span>, а не исходный объект. Поэтому `GET /accounts/{id}` проходит через `TransactionInterceptor`.

При остановке <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine) контейнер вызывает:

1. `preDestroy` — `InitDestroyAnnotationBeanPostProcessor.postProcessBeforeDestruction` вызывает метод с `@PreDestroy`.
2. `destroy` — `DisposableBeanAdapter` вызывает `DisposableBean.destroy()`.

![Рисунок 7. Полный жизненный цикл accountServiceImpl от создания до закрытия контекста](images/07-account-service-lifecycle.png)

---

## 8. Примеры из рабочего проекта по фазам

На собеседовании часто просят пример из реального проекта для конкретной фазы. Таблица связывает каждую фазу с типичной задачей бизнес-приложения на <span style="color:#1A56C4;font-weight:700">Spring Boot</span>.

| Фаза | Пример из рабочего проекта |
|---|---|
| `BeanDefinition` и `BeanFactoryPostProcessor` | `@ConditionalOnProperty(name = "app.kafka.enabled")` решает, регистрировать ли `OrderEventsConsumer`. На тестовом стенде без <span style="color:#1A56C4;font-weight:700">Kafka</span> определение <span style="color:#2E7D32;font-weight:700">bean</span> не появляется. `PropertySourcesPlaceholderConfigurer` подставляет `${PAYMENT_URL}` из переменной окружения. <span style="color:#1A56C4;font-weight:700">Spring Data</span> регистрирует `BeanDefinition` для каждого интерфейса репозитория. |
| Конструктор | `OrderService` получает `OrderRepository` и `PaymentClient` через конструктор в поля `final`. В конструкторе нельзя обращаться к базе: <span style="color:#7B1FA2;font-weight:700">proxy</span> ещё нет, транзакции не будет. |
| Внедрение в поля и `@Value` | Поле `@Value("${payment.retry.max-attempts:3}") int maxAttempts` заполняется после конструктора. |
| `Aware` | `ReportService` реализует `ApplicationContextAware` и при каждом вызове берёт из контекста <span style="color:#2E7D32;font-weight:700">bean</span> с `scope = prototype`, например новый `ReportBuilder` на каждый отчёт. |
| `postProcessBeforeInitialization` | `ConfigurationPropertiesBindingPostProcessor` заполняет `PaymentGatewayProperties` из `application.yml` и проверяет `@Validated` (нужен `spring-boot-starter-validation`). Пустой `url` останавливает старт приложения. |
| `@PostConstruct` | `CurrencyDirectory` загружает справочник валют из базы в `Map<String, Currency>`. `PaymentStrategyRegistry` превращает внедрённый `List<PaymentStrategy>` в `Map<PaymentType, PaymentStrategy>` и падает, если для типа `CARD` нет стратегии. `@Transactional` в `@PostConstruct` не работает. |
| `afterPropertiesSet()` | Обычно это код фреймворка: `LocalContainerEntityManagerFactoryBean` поднимает <span style="color:#1A56C4;font-weight:700">Hibernate</span>, `FlywayMigrationInitializer` выполняет миграции, `JpaRepositoryFactoryBean` разбирает методы репозитория и падает на опечатке в имени <span style="color:#00897B;font-weight:700">derived query</span>. В прикладном коде вместо него пишут `@PostConstruct`. |
| <span style="color:#1A56C4;font-weight:700">custom init-method</span> | Сторонний <span style="color:#1A56C4;font-weight:700">SFTP</span>-клиент (<span style="color:#1A56C4;font-weight:700">SFTP</span> — Secure Shell File Transfer Protocol, защищённая передача файлов) без аннотаций <span style="color:#1A56C4;font-weight:700">Spring</span> объявляют как `@Bean(initMethod = "connect", destroyMethod = "disconnect")`. |
| `postProcessAfterInitialization` | `OrderService` с `@Transactional` получает транзакционный <span style="color:#7B1FA2;font-weight:700">proxy</span>. `NotificationService` с `@Async` получает <span style="color:#7B1FA2;font-weight:700">proxy</span>, который отправляет письмо в отдельном потоке. `TariffService` с `@Cacheable` получает <span style="color:#7B1FA2;font-weight:700">proxy</span> с кэшем. |
| После создания всех <span style="color:#1A56C4;font-weight:700">singleton</span> | Метод с `@EventListener(ApplicationReadyEvent.class)` вызывает транзакционный `CacheWarmupService.warmUp()` другого <span style="color:#2E7D32;font-weight:700">bean</span>: <span style="color:#7B1FA2;font-weight:700">proxy</span> уже готов, транзакция работает. |
| `SmartLifecycle` | Встроенный <span style="color:#1A56C4;font-weight:700">Tomcat</span> и контейнеры слушателей <span style="color:#1A56C4;font-weight:700">Kafka</span> (`@KafkaListener`) стартуют по фазам и останавливаются в обратном порядке. При `server.shutdown=graceful` <span style="color:#1A56C4;font-weight:700">Tomcat</span> дожидается текущих запросов. |
| Уничтожение | `@PreDestroy` в `AuditBuffer` сбрасывает накопленные записи аудита в базу и закрывает `ExecutorService`. Пул <span style="color:#1A56C4;font-weight:700">HikariCP</span> закрывается методом `close()`, который <span style="color:#1A56C4;font-weight:700">Spring</span> находит у `@Bean` автоматически. |

![Рисунок 8. Распределение примеров из проекта lifecycle-jfr по фазам жизненного цикла](images/08-real-project-phases.png)

---

## 9. Транзакция на запросе

Три клиента одновременно вызывают `AccountServiceImpl.findById`, затем `PaymentServiceImpl.findByAccount`. В <span style="color:#D32F2F;font-weight:700">JFR</span> (Java Flight Recorder) у каждого вызова четыре события:

1. `TX methodEnter` (transaction, транзакция) — стек `TransactionInterceptor.invoke` → `TransactionAspectSupport.invokeWithinTransaction` → сам метод. Поток <span style="color:#1A56C4;font-weight:700">virtual</span>.
2. `TX beforeCommit` — `AbstractPlatformTransactionManager.processCommit`, транзакция `readOnly`.
3. `TX afterCommit`.
4. `TX afterCompletion committed`.

Без <span style="color:#7B1FA2;font-weight:700">proxy</span> из фазы <span style="color:#1A56C4;font-weight:700">after</span> этого стека не было бы. `TransactionInterceptor` никто не вызывает вручную: его добавил <span style="color:#C2185B;font-weight:700">advisor</span>, который <span style="color:#7B1FA2;font-weight:700">auto-proxy</span> <span style="color:#1A56C4;font-weight:700">creator</span> нашёл для `@Transactional`.

В `PaymentServiceImpl.findByAccount` два запроса к `PaymentRepository`. У методов `PaymentRepository` есть свой `TransactionInterceptor`, но новую транзакцию он не открывает: по умолчанию `@Transactional` присоединяется к уже открытой транзакции сервиса. Поэтому оба `select` идут в одной транзакции и через одно соединение.

![Рисунок 9. Прохождение HTTP-запроса (HTTP — HyperText Transfer Protocol) через транзакционный proxy и события TX в JFR](images/09-request-transaction.png)

---

## 10. Виртуальные потоки трёх клиентов

`ConcurrentAccountRequests` создаёт фабрику `Thread.ofVirtual().name("user-", 1)` и передаёт её в `Executors.newThreadPerTaskExecutor`.

В записи три события `VIRTUAL start` для `user-1`, `user-2`, `user-3`. После них идут события `TX methodEnter` (transaction, транзакция) с `id=1`, `id=2`, `id=3`.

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

Стартовые <span style="color:#1A56C4;font-weight:700">callbacks</span> <span style="color:#2E7D32;font-weight:700">bean</span> выполняются на <span style="color:#1A56C4;font-weight:700">platform</span>-потоке, который запускает <span style="color:#1A56C4;font-weight:700">Spring</span>. Запросы уже выполняются на <span style="color:#1A56C4;font-weight:700">virtual</span>-потоках.

Если виртуальный поток `user-N` ждёт и не может отцепиться от <span style="color:#1A56C4;font-weight:700">carrier</span>, <span style="color:#1A56C4;font-weight:700">JVM</span> (Java Virtual Machine) создаёт событие `jdk.VirtualThreadPinned`. Как его включить в ту же запись — пункт 2.6.

![Рисунок 10. Platform-поток старта Spring и виртуальные потоки трёх клиентов user-1, user-2, user-3](images/10-virtual-threads-clients.png)

---

## 11. Как запускать

### 11.1. PostgreSQL

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr/src/main/resources/docker-lifecycle-jfr
cp .env.example .env
docker compose up -d
docker exec lifecycle-jfr-postgres pg_isready -U app -d lifecycle_jfr
```

База `lifecycle_jfr`, пользователь `app`, пароль `app`, порт хоста **5436**. Таблицы создаёт <span style="color:#1A56C4;font-weight:700">Flyway</span> при старте приложения, а не <span style="color:#1A56C4;font-weight:700">init</span>-скрипт <span style="color:#1A56C4;font-weight:700">Docker</span>.

![Рисунок 11.1. Подготовка конфигурации и запуск контейнера PostgreSQL в Docker](images/11-1-run-postgresql.png)

### 11.2. Приложение

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun
```

На <span style="color:#1A56C4;font-weight:700">Windows</span> без <span style="color:#1A56C4;font-weight:700">WSL</span> (Windows Subsystem for Linux, подсистема Windows для Linux) выполните `gradlew.bat bootRun` из той же папки. Из <span style="color:#1A56C4;font-weight:700">IntelliJ IDEA</span> запускайте конфигурацию `LifecycleJfrApplication`.

После строки `Started LifecycleJfrApplication` в консоли появятся блоки `[bpp]`, `[proxy]`, `[demo]` и `=== JFR: жизненный цикл бина ===` (<span style="color:#D32F2F;font-weight:700">JFR</span> — Java Flight Recorder). Приложение продолжает слушать `http://127.0.0.1:8086`. Повторить запросы вручную:

```bash

curl http://127.0.0.1:8086/accounts/1
curl http://127.0.0.1:8086/accounts/1/payments
```

Если порт 8086 занят, запустите на другом порту:

```bash

./gradlew bootRun --args="--server.port=8087"
```

Остановка: `Ctrl+C`. При выходе в консоли ещё раз появятся `preDestroy` и `destroy`.

![Рисунок 11.2. Запуск Spring Boot, вывод консоли, ручные запросы и остановка приложения](images/11-2-run-application.png)

### 11.3. Повторно напечатать запись

После старта файл записи лежит в `lifecycle-jfr/build/lifecycle.jfr`. Печать без повторного старта:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew printLifecycleJfr
```

Просмотр всех событий <span style="color:#1A56C4;font-weight:700">Spring</span> утилитой <span style="color:#1A56C4;font-weight:700">JDK</span> (Java Development Kit):

```bash

jfr print --events org.springframework.core.metrics.jfr.FlightRecorderStartupEvent lifecycle-jfr/build/lifecycle.jfr
```

Короткое имя `StartupEvent` ничего не напечатает: `jfr print` ищет событие по полному значению `@Name`.

![Рисунок 11.3. Повторное чтение сохранённого файла lifecycle.jfr без запуска приложения](images/11-3-reprint-recording.png)

---

## 12. Как смотреть самому

### 12.1. Консоль: `[lifecycle]`, `[bpp]`, `[proxy]`, SQL (Structured Query Language)

| Префикс | Когда появляется | Что искать |
|---|---|---|
| `[lifecycle]` | во время старта, в момент <span style="color:#1A56C4;font-weight:700">callback</span> | порядок шагов каждого <span style="color:#2E7D32;font-weight:700">bean</span> |
| `[bpp]` | после `Started` | позиция собственного `BeanPostProcessor` и `CommonAnnotationBeanPostProcessor` |
| `[proxy]` | после `Started` | какие <span style="color:#2E7D32;font-weight:700">bean</span> стали <span style="color:#7B1FA2;font-weight:700">proxy</span> и какие у них <span style="color:#C2185B;font-weight:700">advisors</span> |
| `o.s.jdbc.core.JdbcTemplate` | на старте и на запросе | <span style="color:#00897B;font-weight:700">SQL</span>, который написал разработчик |
| `org.hibernate.SQL` | на запросе | <span style="color:#00897B;font-weight:700">SQL</span>, который <span style="color:#1A56C4;font-weight:700">Hibernate</span> сгенерировал из <span style="color:#00897B;font-weight:700">derived query</span> и <span style="color:#00897B;font-weight:700">JPQL</span> (Jakarta Persistence Query Language, язык запросов Jakarta Persistence) |

Для `accountServiceImpl` строки `[lifecycle]` идут в таком порядке: `constructor` → `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` → `postConstruct` → `afterPropertiesSet` → `postProcessAfterInitialization` с `aopProxy=`.

Для `jdbcTemplate` строки `postProcessBeforeInitialization` и `postProcessAfterInitialization` идут без пометки `aopProxy=`. Это значит, что <span style="color:#2E7D32;font-weight:700">bean</span> прошёл через `BeanPostProcessor` без изменений.

Для `paymentRepository` первые две строки показывают тип `JpaRepositoryFactoryBean`, а третья — `$Proxy…`. Это объект из `getObject()`.

![Рисунок 12.1. Структура консольного вывода Spring Boot: префиксы и логи SQL](images/12-1-console-output.png)

### 12.2. Файл `.jfr` и фильтр

Печать делит события на четыре группы:

- `STARTUP` — фазы контейнера и `instantiate` нужных <span style="color:#2E7D32;font-weight:700">bean</span>;
- `BEAN` — <span style="color:#1A56C4;font-weight:700">callbacks</span> жизненного цикла;
- `VIRTUAL` — только потоки `user-*`;
- `TX` (transaction, транзакция) — транзакции методов сервисов.

Под строками `BEAN` и `TX` напечатаны кадры стека из пакетов `org.springframework` и `com.example.lifecycle`. По ним видно, какой класс контейнера выполнил шаг: `AbstractAutowireCapableBeanFactory.doCreateBean`, `InitDestroyAnnotationBeanPostProcessor`, `TransactionInterceptor`.

События `STARTUP` с `instantiate` отсортированы по началу шага. Внешний <span style="color:#2E7D32;font-weight:700">bean</span> (`accountController`) начинает создаваться раньше своих зависимостей, поэтому в блоке `STARTUP` контроллер может стоять выше `dataSource`. Настоящий порядок <span style="color:#1A56C4;font-weight:700">callbacks</span> показывает блок `BEAN`: сначала `dataSource`, потом <span style="color:#1A56C4;font-weight:700">Flyway</span>, потом <span style="color:#1A56C4;font-weight:700">Hibernate</span>, потом репозиторий, потом сервис.

Условие записи задано в двух местах:

1. `LifecycleRecording.start` включает только перечисленные типы событий и не включает <span style="color:#1A56C4;font-weight:700">GC</span> (Garbage Collection, сборка мусора), сэмплы <span style="color:#1A56C4;font-weight:700">CPU</span> (Central Processing Unit, центральный процессор) и загрузку классов.
2. `LifecycleTraceProcessor` и `PrintLifecycleRecording` отбрасывают служебные <span style="color:#2E7D32;font-weight:700">bean</span> <span style="color:#1A56C4;font-weight:700">Spring Boot</span>: <span style="color:#1A56C4;font-weight:700">health</span>, <span style="color:#1A56C4;font-weight:700">metrics</span>, <span style="color:#1A56C4;font-weight:700">properties</span>.

![Рисунок 12.2. Двухступенчатая фильтрация записи .jfr и четыре группы событий в консоли](images/12-2-jfr-file-and-filter.png)

### 12.3. Java Mission Control

Откройте `lifecycle-jfr/build/lifecycle.jfr` в <span style="color:#D32F2F;font-weight:700">Java Mission Control</span> (<span style="color:#D32F2F;font-weight:700">JMC</span>). События <span style="color:#1A56C4;font-weight:700">Spring</span> лежат в категории **Spring Application**, события проекта — в **Lifecycle Demo**. Если событий не видно, в <span style="color:#1A56C4;font-weight:700">Event Browser</span> включите типы `Bean lifecycle step` и `Service transaction`.

![Рисунок 12.3. Просмотр файла lifecycle.jfr в Java Mission Control (Event Browser)](images/12-3-java-mission-control.png)

---

## 13. Практические задания по шагам

Задания на каждый из одиннадцати шагов конспекта лежат в каталоге [`lessons`](lessons/README.md): один шаг — один урок. Там же команды запуска, какие строки искать в консоли и как включить сценарий свойством `lifecycle.practice.*`.

![Рисунок 13. Связь 11 шагов конспекта с практическими уроками в lessons/README.md](images/13-practice-lessons.png)
