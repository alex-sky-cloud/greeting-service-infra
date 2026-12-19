# Жизненный цикл bean в Spring Boot: трассировка через JFR

Документ описывает проект `lifecycle-jfr`. Проект показывает на живом запуске Spring Boot, в каком порядке контейнер создаёт **bean**, вызывает **callbacks** (обратные вызовы контейнера), пропускает каждый **bean** через `BeanPostProcessor` и оборачивает часть из них в **proxy**.

Главный акцент документа — две фазы `BeanPostProcessor`:

- `postProcessBeforeInitialization` — обработка **bean** до методов инициализации;
- `postProcessAfterInitialization` — обработка **bean** после методов инициализации, где работает **auto-proxy** (автоматическое создание proxy).

Запись событий ведёт JDK Flight Recorder (JFR). В консоль попадают только шаги нужных **bean**, а не вся JVM.

Стек не реактивный: Java 27, Spring Boot 4, Spring MVC, JDBC, Flyway, PostgreSQL. После старта три клиента читают счета через HTTP в виртуальных потоках, созданных через `Executors`.

К каждой фазе дан пример из рабочего проекта Spring Boot. На собеседовании обычно просят именно такой пример: «что в реальном проекте происходит на этой фазе».

---

## Оглавление

- [1. Зачем нужен проект](#1-зачем-нужен-проект)
- [2. Что JFR записывает сам и чего не записывает](#2-что-jfr-записывает-сам-и-чего-не-записывает)
    - [2.1. Шаги `ApplicationStartup`](#21-шаги-applicationstartup)
    - [2.2. Какие шаги `ApplicationStartup` не показывает](#22-какие-шаги-applicationstartup-не-показывает)
    - [2.3. Как проект дополняет запись](#23-как-проект-дополняет-запись)
- [3. Как устроен проект](#3-как-устроен-проект)
    - [3.1. Каталоги](#31-каталоги)
    - [3.2. Какие bean наблюдаем](#32-какие-bean-наблюдаем)
    - [3.3. Один endpoint и три клиента](#33-один-endpoint-и-три-клиента)
- [4. Как Spring Boot создаёт `DataSource`](#4-как-spring-boot-создаёт-datasource)
- [5. `BeanPostProcessor`: фазы before и after](#5-beanpostprocessor-фазы-before-и-after)
    - [5.1. Через `BeanPostProcessor` проходит каждый bean](#51-через-beanpostprocessor-проходит-каждый-bean)
    - [5.2. Порядок `BeanPostProcessor` в проекте](#52-порядок-beanpostprocessor-в-проекте)
    - [5.3. `postProcessBeforeInitialization`](#53-postprocessbeforeinitialization)
    - [5.4. Инициализация между before и after](#54-инициализация-между-before-и-after)
    - [5.5. `postProcessAfterInitialization` и auto-proxy](#55-postprocessafterinitialization-и-auto-proxy)
    - [5.6. Что получили bean проекта](#56-что-получили-bean-проекта)
- [6. Жизненный цикл `accountService` по шагам](#6-жизненный-цикл-accountservice-по-шагам)
- [7. Примеры из рабочего проекта по фазам](#7-примеры-из-рабочего-проекта-по-фазам)
- [8. Транзакция на запросе](#8-транзакция-на-запросе)
- [9. Виртуальные потоки трёх клиентов](#9-виртуальные-потоки-трёх-клиентов)
- [10. Как запускать](#10-как-запускать)
    - [10.1. PostgreSQL](#101-postgresql)
    - [10.2. Приложение](#102-приложение)
    - [10.3. Повторно напечатать запись](#103-повторно-напечатать-запись)
- [11. Как смотреть самому](#11-как-смотреть-самому)
    - [11.1. Консоль: `[lifecycle]`, `[bpp]`, `[proxy]`, `[tx]`](#111-консоль-lifecycle-bpp-proxy-tx)
    - [11.2. Файл `.jfr` и фильтр](#112-файл-jfr-и-фильтр)
    - [11.3. Java Mission Control](#113-java-mission-control)
- [12. Практическое задание](#12-практическое-задание)

---

## 1. Зачем нужен проект

Схема жизненного цикла из учебника не показывает, какие классы Spring реально участвуют в каждой фазе. Проект нужен, чтобы увидеть этот порядок на живом старте и на HTTP-запросе.

На старте контейнер выполняет такие действия:

1. Контейнер разбирает классы `@Configuration` и регистрирует `BeanDefinition`.
2. Автоконфигурация Spring Boot создаёт `DataSource` типа `HikariDataSource`.
3. Flyway выполняет миграции базы данных.
4. Контейнер создаёт `AccountService`: вызывает конструктор, **callbacks** интерфейсов `Aware`, метод с `@PostConstruct`, `afterPropertiesSet()` и в конце оборачивает объект в транзакционный **proxy**.
5. Контейнер передаёт контроллеру **proxy**, а не исходный объект `AccountService`.

На запросе три виртуальных потока одновременно вызывают `GET /accounts/{id}`. Каждый запрос проходит через `@Transactional`, читает PostgreSQL и завершается `commit`.

---

## 2. Что JFR записывает сам и чего не записывает

### 2.1. Шаги `ApplicationStartup`

JFR сам не знает о Spring. Spring пишет в запись JFR свои шаги запуска, если в `main` подключить `FlightRecorderApplicationStartup`.

- Источник: https://docs.spring.io/spring-framework/reference/core/beans/context-introduction.html

> The default ApplicationStartup implementation is a no-op variant, for minimal overhead. This means no metrics will be collected during application startup by default. Spring Framework ships with an implementation for tracking startup steps with Java Flight Recorder: FlightRecorderApplicationStartup.

**Перевод:**

> Реализация `ApplicationStartup` по умолчанию ничего не делает, чтобы не добавлять накладных расходов. Поэтому по умолчанию при старте приложения метрики не собираются. Spring Framework поставляет реализацию, которая записывает шаги запуска через Java Flight Recorder: `FlightRecorderApplicationStartup`.

В `LifecycleJfrApplication` порядок такой: сначала открывается запись JFR, затем вызывается `setApplicationStartup`, затем `run`. Если включить запись после `refresh`, шаги `spring.beans.instantiate` в файл не попадут.

Шаг `spring.beans.instantiate` отмечает создание **bean** и его зависимостей.

- Источник: https://docs.spring.io/spring-framework/reference/core/appendix/application-startup-steps.html

> `spring.beans.instantiate` — Instantiation of a bean and its dependencies. Tags: `beanName` the name of the bean, `beanType` the type required at the injection point.

**Перевод:**

> `spring.beans.instantiate` — создание bean и его зависимостей. Теги: `beanName` — имя bean, `beanType` — тип, который запрошен в точке внедрения.

В JFR эти шаги записаны как события `org.springframework.core.metrics.jfr.FlightRecorderStartupEvent` в категории **Spring Application**.

### 2.2. Какие шаги `ApplicationStartup` не показывает

`ApplicationStartup` записывает фазы контейнера: `refresh`, разбор конфигурационных классов и `instantiate`.

Отдельных событий для **callbacks** жизненного цикла в нём нет. В записи не видно таких шагов:

- вызов метода с `@PostConstruct`;
- вызов `InitializingBean.afterPropertiesSet()`;
- вызов `postProcessBeforeInitialization` и `postProcessAfterInitialization`;
- момент, когда **bean** становится **proxy**;
- вход в метод с `@Transactional` и `commit`.

Вызов `@PostConstruct` происходит внутри шага `instantiate` того же **bean**, поэтому отдельной строки у него нет. Транзакция на HTTP-запросе к запуску контекста не относится, и `FlightRecorderApplicationStartup` её не записывает.

### 2.3. Как проект дополняет запись

Проект добавляет собственные события JFR и включает только нужные типы событий:

| Событие | Кто пишет | Что показывает |
|---|---|---|
| `FlightRecorderStartupEvent` | Spring | `refresh`, `instantiate`, разбор `@Configuration` |
| `com.example.lifecycle.jfr.BeanStep` | `BeanSteps` и `LifecycleTraceProcessor` | конструктор, `Aware`, BPP before и after, `@PostConstruct`, **proxy**, destroy |
| `com.example.lifecycle.jfr.TransactionStep` | `AccountService` и `TransactionJfrSynchronization` | вход в метод, `beforeCommit`, `afterCommit` |
| `jdk.VirtualThreadStart` | JVM | потоки `user-1` … `user-3` |

`LifecycleTraceProcessor` — собственный `BeanPostProcessor` проекта. Spring вызывает его для каждого **bean**, но он пишет событие только для `DataSource`, Flyway, `JdbcTemplate`, `transactionManager` и **bean** счетов. Остальные сотни **bean** Spring Boot он пропускает без записи.

Шаблон `src/main/resources/jfr/lifecycle.jfc` описывает тот же узкий набор событий. Он нужен, если запись включают флагом `-XX:StartFlightRecording:settings=…`, а не из `main`.

- Источник: https://docs.oracle.com/en/java/javase/26/jfapi/flight-recorder-configurations.html

> Specify which configuration to use with the settings command-line option when starting a recording.

**Перевод:**

> Какую конфигурацию использовать, задают параметром командной строки `settings` при старте записи.

---

## 3. Как устроен проект

### 3.1. Каталоги

`lifecycle-jfr` — отдельный Gradle-проект в корне репозитория, рядом с `profiling-study` и `reactive-study`.

| Путь | Назначение |
|---|---|
| `src/main/java/com/example/lifecycle` | код приложения |
| `src/main/resources/db/migration` | миграции Flyway: схема, таблица `accounts`, три счёта |
| `src/main/resources/docker-lifecycle-jfr` | PostgreSQL 16.4 в Docker, порт **5436** |
| `src/main/resources/jfr/lifecycle.jfc` | узкий шаблон JFR |
| `docs/bean-lifecycle-jfr.md` | этот документ |
| `build/lifecycle.jfr` | файл записи после старта |

Порт 5436 выбран так, чтобы не пересекаться с `docker-greeting` (5432), `docker-reactive-study` (5434) и `docker-reactor-workshop` (5435).

### 3.2. Какие bean наблюдаем

Цепочка зависимостей на старте:

1. `DataSourceConfiguration$Hikari` из автоконфигурации создаёт **bean** `dataSource` типа `HikariDataSource`.
2. `FlywayAutoConfiguration` получает этот `DataSource` и выполняет миграции `V0`…`V2`.
3. **Bean** `jdbcTemplate` получает тот же `DataSource`.
4. `AccountRepository` получает `JdbcTemplate`. Класс помечен `@Repository`.
5. `AccountService` получает `AccountRepository`, проходит **callbacks** и становится CGLIB-**proxy** из-за `@Transactional`.
6. `AccountController` получает уже **proxy** `AccountService`.
7. `JdbcTransactionManager` регистрируется как **bean** `transactionManager`.

`DataSourceProbeConfig` сам пул соединений не создаёт. Его конструктор принимает готовый `DataSource`. Так видно, что `DataSource` пришёл из автоконфигурации, а не из собственного метода `@Bean`.

### 3.3. Один endpoint и три клиента

Контроллер содержит один метод: `GET /accounts/{id}`.

После строки `Started LifecycleJfrApplication` контейнер вызывает два `ApplicationRunner`:

1. `BeanPostProcessorChain` печатает порядок всех `BeanPostProcessor` и **advisors** у **proxy** (раздел 5).
2. `ConcurrentAccountRequests` создаёт `Executors.newThreadPerTaskExecutor` на фабрике виртуальных потоков с именами `user-1`, `user-2`, `user-3`. Каждый поток запрашивает свой счёт через HTTP. Затем запись выгружается в `build/lifecycle.jfr` и печатается в консоль.

После этого приложение продолжает слушать порт 8086.

Виртуальные потоки для Tomcat включает свойство `spring.threads.virtual.enabled`.

- Источник: https://docs.spring.io/spring-boot/reference/features/spring-application.html

> To enable virtual threads, set the `spring.threads.virtual.enabled` property to `true`.

**Перевод:**

> Чтобы включить виртуальные потоки, задайте свойству `spring.threads.virtual.enabled` значение `true`.

---

## 4. Как Spring Boot создаёт `DataSource`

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
4. Строки `HikariPool-1 - Starting...` и миграции Flyway до версии `2 - seed accounts`.
5. BPP after для `flywayInitializer`.
6. Только после этого конструктор `AccountRepository`.

Поэтому метод с `@PostConstruct` у `AccountService` уже находит в таблице строку с `id = 1`.

---

## 5. `BeanPostProcessor`: фазы before и after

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
  InfrastructureAdvisorAutoProxyCreator -> proxy для @Transactional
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
6. Контейнер сохраняет в кэше singleton и внедряет в другие **bean** объект, который вернул последний BPP. Для `AccountService` это **proxy**.

### 5.1. Через `BeanPostProcessor` проходит каждый bean

Контейнер не выбирает, какие **bean** передавать в BPP. Он передаёт через весь список BPP каждый **bean**: прикладной (`accountService`) и инфраструктурный (`dataSource`, `flyway`, `jdbcTemplate`, `transactionManager`).

Поэтому в журнале `[lifecycle]` видны строки `postProcessBeforeInitialization` и `postProcessAfterInitialization` для `jdbcTemplate`. Эти строки не означают, что BPP настраивает `JdbcTemplate`. Они означают только одно: `JdbcTemplate`, как и любой **bean**, прошёл через список BPP.

Большинство BPP проверяет тип **bean** или его аннотации и возвращает тот же объект. Для `JdbcTemplate` ни один BPP ничего не изменил: после фазы after в контейнере лежит объект класса `JdbcTemplate`, а не **proxy**. Вывод `[proxy]` это подтверждает:

```text
[proxy] jdbcTemplate  class=org.springframework.jdbc.core.JdbcTemplate
[proxy]     не AOP-прокси
```

Для `AccountRepository` результат другой: в фазе after BPP подменяет объект на **proxy** (раздел 5.5).

### 5.2. Порядок `BeanPostProcessor` в проекте

`BeanPostProcessorChain` печатает список BPP в том порядке, в котором контейнер их вызывает:

```text
[bpp] 1. org.springframework.context.support.ApplicationContextAwareProcessor
[bpp] 2. org.springframework.boot.web.server.servlet.context.WebApplicationContextServletContextAwareProcessor
[bpp] 3. org.springframework.context.annotation.ConfigurationClassPostProcessor$ImportAwareBeanPostProcessor
[bpp] 4. org.springframework.context.support.PostProcessorRegistrationDelegate$BeanPostProcessorChecker
[bpp] 5. org.springframework.boot.context.properties.ConfigurationPropertiesBindingPostProcessor
[bpp] 6. org.springframework.boot.jdbc.autoconfigure.HikariJdbcConnectionDetailsBeanPostProcessor
[bpp] 7. org.springframework.aop.framework.autoproxy.InfrastructureAdvisorAutoProxyCreator
[bpp] 8. org.springframework.dao.annotation.PersistenceExceptionTranslationPostProcessor
[bpp] 9. com.example.lifecycle.jfr.LifecycleTraceProcessor
[bpp] 10. org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointConfiguration$HealthEndpointGroupsBeanPostProcessor
[bpp] 11. org.springframework.boot.micrometer.metrics.autoconfigure.MeterRegistryPostProcessor
[bpp] 12. org.springframework.boot.micrometer.observation.autoconfigure.ObservationRegistryPostProcessor
[bpp] 13. org.springframework.boot.web.server.WebServerFactoryCustomizerBeanPostProcessor
[bpp] 14. org.springframework.boot.web.error.ErrorPageRegistrarBeanPostProcessor
[bpp] 15. org.springframework.context.annotation.CommonAnnotationBeanPostProcessor
[bpp] 16. org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor
[bpp] 17. org.springframework.context.support.ApplicationListenerDetector
```

Из этого списка следуют два важных факта.

**Первый факт: собственный BPP вызывается раньше `@PostConstruct`.** `LifecycleTraceProcessor` стоит девятым, а `CommonAnnotationBeanPostProcessor` — пятнадцатым. `CommonAnnotationBeanPostProcessor` реализует `MergedBeanDefinitionPostProcessor`, и при регистрации Spring переносит такие внутренние BPP в конец списка.

- Источник: https://github.com/spring-projects/spring-framework/blob/main/spring-context/src/main/java/org/springframework/context/support/PostProcessorRegistrationDelegate.java

> Finally, re-register all internal BeanPostProcessors.

**Перевод:**

> Наконец, повторно зарегистрировать все внутренние BeanPostProcessor.

**Второй факт: собственный BPP в фазе after получает уже proxy.** `InfrastructureAdvisorAutoProxyCreator` (7) и `PersistenceExceptionTranslationPostProcessor` (8) реализуют `Ordered`, а `LifecycleTraceProcessor` не реализует. Spring вызывает BPP с `Ordered` раньше BPP без порядка. Поэтому `LifecycleTraceProcessor` видит класс `AccountService$$SpringCGLIB$$0`, а не `AccountService`.

### 5.3. `postProcessBeforeInitialization`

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

**Что видно в проекте.** Для `accountService` журнал показывает такой порядок: `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` собственного BPP → `postConstruct`. Метод `setApplicationStartup` вызывает `ApplicationContextAwareProcessor` (BPP номер 1), а `@PostConstruct` вызывает `CommonAnnotationBeanPostProcessor` (BPP номер 15).

**Пример из рабочего проекта.** В платёжном сервисе есть класс `PaymentGatewayProperties` с `@ConfigurationProperties("payment.gateway")` и `@Validated`. В фазе before `ConfigurationPropertiesBindingPostProcessor` заполняет поля `url` и `timeout` из `application.yml` и проверяет их (проверку выполняет Bean Validation из `spring-boot-starter-validation`). Если `payment.gateway.url` не задан, приложение не стартует. Ошибку видно сразу при развёртывании, а не на первом платеже.

### 5.4. Инициализация между before и after

Между двумя фазами BPP контейнер вызывает методы инициализации **bean**: сначала `afterPropertiesSet()` из `InitializingBean`, затем custom init-method.

В проекте это видно на двух инфраструктурных **bean**:

1. **`jdbcTemplate`.** Класс `JdbcTemplate` наследует `JdbcAccessor`, а `JdbcAccessor` реализует `InitializingBean`. В `afterPropertiesSet()` он заранее создаёт `SQLExceptionTranslator`, но только при `lazyInit = false`. По умолчанию `lazyInit = true`, поэтому транслятор появится при первом `SQLException`.
2. **`flywayInitializer`.** Класс `FlywayMigrationInitializer` реализует `InitializingBean`. В его `afterPropertiesSet()` Flyway выполняет миграции. Поэтому строки миграций в журнале стоят между BPP before и BPP after этого **bean**.

- Источник: https://docs.spring.io/spring-boot/api/java/org/springframework/boot/flyway/autoconfigure/FlywayMigrationInitializer.html

> InitializingBean used to trigger Flyway migration through the FlywayMigrationStrategy.

**Перевод:**

> InitializingBean, который запускает миграцию Flyway через FlywayMigrationStrategy.

**Пример из рабочего проекта.** В приложении на Spring Data JPA **bean** `entityManagerFactory` типа `LocalContainerEntityManagerFactoryBean` в `afterPropertiesSet()` поднимает Hibernate: читает классы `@Entity`, строит метамодель и проверяет схему (`ddl-auto: validate`). Если в таблице `orders` нет колонки `status`, приложение падает на этом шаге, ещё до приёма запросов.

### 5.5. `postProcessAfterInitialization` и auto-proxy

**Когда вызывается.** Контейнер вызывает этот метод после всех методов инициализации. **Bean** полностью готов, поэтому именно здесь BPP оборачивают его в **proxy**.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/beans/factory/config/BeanPostProcessor.html

> Typically, post-processors that populate beans via marker interfaces or the like will implement postProcessBeforeInitialization(Object, String), while post-processors that wrap beans with proxies will normally implement postProcessAfterInitialization(Object, String).

**Перевод:**

> Как правило, BPP, которые заполняют bean через интерфейсы-маркеры и подобные механизмы, реализуют postProcessBeforeInitialization(Object, String), а BPP, которые оборачивают bean в proxy, обычно реализуют postProcessAfterInitialization(Object, String).

**Что такое auto-proxy.** **Auto-proxy** (автоматическое создание proxy) — механизм, в котором BPP сам решает, нужен ли **bean** **proxy**. Решение строится на **advisors**.

**Advisor** (советник) — объект Spring AOP из двух частей:

- **pointcut** (правило отбора) — какие классы и методы подходят, например «методы с `@Transactional`»;
- **advice** (действие) — код, который выполняется вокруг подходящего метода, например `TransactionInterceptor` открывает и завершает транзакцию.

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

1. **`InfrastructureAdvisorAutoProxyCreator`** оборачивает `AccountService`. У **proxy** один **advisor** — `BeanFactoryTransactionAttributeSourceAdvisor`, его **advice** — `TransactionInterceptor`. Этот BPP учитывает только инфраструктурные **advisors** Spring. В проекте нет AspectJ, поэтому Spring зарегистрировал именно его. В приложении с собственными аспектами `@Aspect` на этом месте стоит `AnnotationAwareAspectJAutoProxyCreator`.
2. **`PersistenceExceptionTranslationPostProcessor`** оборачивает `AccountRepository`, потому что класс помечен `@Repository`. У **proxy** **advisor** `PersistenceExceptionTranslationAdvisor`: он переводит исключения доступа к данным в иерархию `DataAccessException`. Транзакцию этот **proxy** не открывает.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/aop/framework/autoproxy/InfrastructureAdvisorAutoProxyCreator.html

> Auto-proxy creator that considers infrastructure Advisor beans only, ignoring any application-defined Advisors.

**Перевод:**

> Создатель auto-proxy, который учитывает только инфраструктурные bean-advisors и игнорирует advisors, определённые приложением.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/dao/annotation/PersistenceExceptionTranslationPostProcessor.html

> Bean post-processor that automatically applies persistence exception translation to any bean marked with Spring's @Repository annotation, adding a corresponding PersistenceExceptionTranslationAdvisor to the exposed proxy (either an existing AOP proxy or a newly generated proxy that implements all of the target's interfaces).

**Перевод:**

> BPP, который автоматически применяет трансляцию исключений персистентности к каждому bean с аннотацией Spring @Repository. Он добавляет соответствующий PersistenceExceptionTranslationAdvisor к открытому наружу proxy: к уже существующему AOP-proxy или к новому proxy, который реализует все интерфейсы целевого объекта.

Вывод `[proxy]` показывает **advisors** обоих **proxy**:

```text
[proxy] accountRepository  class=com.example.lifecycle.account.AccountRepository$$SpringCGLIB$$0
[proxy]     advisor=org.springframework.dao.annotation.PersistenceExceptionTranslationAdvisor
[proxy] accountService  class=com.example.lifecycle.account.AccountService$$SpringCGLIB$$0
[proxy]     advisor=org.springframework.transaction.interceptor.BeanFactoryTransactionAttributeSourceAdvisor
```

У `AccountRepository` и `AccountService` нет интерфейсов, а Spring Boot по умолчанию создаёт **proxy** классов. Поэтому оба **proxy** — подклассы CGLIB с суффиксом `$$SpringCGLIB$$0`.

**Пример из рабочего проекта.** В сервисе заказов `OrderService.placeOrder()` помечен `@Transactional`. В фазе after `InfrastructureAdvisorAutoProxyCreator` оборачивает `OrderService` в **proxy**, и `OrderController` получает этот **proxy**. Когда `placeOrder()` сохраняет заказ и затем бросает `PaymentDeclinedException` (наследник `RuntimeException`), **proxy** откатывает транзакцию, и строка заказа в базе не остаётся.

**Пример из рабочего проекта для `@Repository`.** Класс `CustomerDao` с `@Repository` работает с `EntityManager` напрямую. При дубликате email Hibernate бросает `ConstraintViolationException`. **Proxy** от `PersistenceExceptionTranslationPostProcessor` переводит его в `DataIntegrityViolationException`. `@RestControllerAdvice` ловит `DataIntegrityViolationException` и возвращает HTTP 409, не завися от Hibernate.

В проекте `lifecycle-jfr` этот перевод почти не заметен: `JdbcTemplate` сам переводит `SQLException` в `DataAccessException`. **Proxy** у `AccountRepository` всё равно создаётся, потому что решение принимает аннотация `@Repository`, а не код внутри класса.

### 5.6. Что получили bean проекта

| Bean | Что сделали BPP before | Инициализация между фазами | Что сделали BPP after | Что лежит в контейнере |
|---|---|---|---|---|
| `dataSource` | ничего не изменили | — | ничего не изменили | `HikariDataSource`, пул ещё не запущен |
| `flywayInitializer` | ничего не изменили | `afterPropertiesSet()` выполняет миграции | ничего не изменили | `FlywayMigrationInitializer` |
| `jdbcTemplate` | ничего не изменили | `afterPropertiesSet()` из `JdbcAccessor` | ничего не изменили: ни один **advisor** не подошёл | `JdbcTemplate` |
| `accountRepository` | ничего не изменили | — | `PersistenceExceptionTranslationPostProcessor` создал **proxy** | `AccountRepository$$SpringCGLIB$$0` |
| `accountService` | `setApplicationStartup()`, затем `@PostConstruct` | `afterPropertiesSet()` | `InfrastructureAdvisorAutoProxyCreator` создал **proxy** | `AccountService$$SpringCGLIB$$0` |
| `dataSourceProbeConfig` | `@PostConstruct` | — | ничего не изменили | `DataSourceProbeConfig$$SpringCGLIB$$0` |

У `dataSourceProbeConfig` класс CGLIB появился раньше всех BPP. `ConfigurationClassPostProcessor` ещё на этапе `BeanDefinition` заменяет класс `@Configuration` подклассом CGLIB, поэтому конструктор уже вызывается у подкласса. Это не AOP-**proxy**: у объекта нет **advisors**, и журнал помечает его как `configurationSubclass=`, а не `aopProxy=`.

- Источник: https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/context/annotation/ConfigurationClassPostProcessor.html

> Prepare the Configuration classes for servicing bean requests at runtime by replacing them with CGLIB-enhanced subclasses.

**Перевод:**

> Подготовить классы Configuration к обслуживанию запросов bean во время работы, заменив их подклассами, расширенными через CGLIB.

---

## 6. Жизненный цикл `accountService` по шагам

События `BEAN` записываются в момент **callback**. Поэтому их порядок совпадает с настоящим порядком жизненного цикла.

```plantuml

@startuml
skinparam dpi 140
skinparam sequenceFontSize 18
skinparam sequenceMessageAlign center
autonumber
participant "AbstractAutowireCapableBeanFactory" as F
participant "AccountService" as S
participant "ApplicationContextAwareProcessor" as A
participant "LifecycleTraceProcessor" as B
participant "CommonAnnotationBeanPostProcessor" as C
participant "InfrastructureAdvisorAutoProxyCreator" as P

F -> S: constructor(AccountRepository)
F -> S: setBeanName
F -> A: postProcessBeforeInitialization
A -> S: setApplicationStartup
F -> B: postProcessBeforeInitialization
F -> C: postProcessBeforeInitialization
C -> S: @PostConstruct warmAccountTable
F -> S: afterPropertiesSet
F -> P: postProcessAfterInitialization
P --> F: proxy AccountService$$SpringCGLIB$$0
F -> B: postProcessAfterInitialization (получает proxy)
@enduml
```

Что происходит по шагам:

1. **Конструктор.** `ConstructorResolver.autowireConstructor` вызывает конструктор и передаёт `AccountRepository`. Зависимость уже внедрена, **callbacks** ещё не вызывались.
2. **`setBeanName`.** Метод `AbstractAutowireCapableBeanFactory.invokeAwareMethods` передаёт **bean** его имя.
3. **`setApplicationStartup`.** `ApplicationContextAwareProcessor` в фазе before передаёт объект `ApplicationStartup`.
4. **`postProcessBeforeInitialization` собственного BPP.** `LifecycleTraceProcessor` записывает событие. `@PostConstruct` ещё не вызван.
5. **`@PostConstruct`.** `CommonAnnotationBeanPostProcessor` вызывает `warmAccountTable`. Метод читает счёт с `id = 1` и пишет `seedRowsChecked=1`.
6. **`afterPropertiesSet`.** Метод `invokeInitMethods` вызывает его сразу после фазы before.
7. **`postProcessAfterInitialization`.** `InfrastructureAdvisorAutoProxyCreator` возвращает **proxy**. Собственный BPP уже получает **proxy** и пишет `aopProxy=AccountService$$SpringCGLIB$$0`.

Конструктор контроллера печатает `AccountService type=AccountService$$SpringCGLIB$$0`. Контроллер получил **proxy**, а не исходный объект. Поэтому `GET /accounts/{id}` проходит через `TransactionInterceptor`.

При остановке JVM контейнер вызывает:

1. `preDestroy` — `InitDestroyAnnotationBeanPostProcessor.postProcessBeforeDestruction` вызывает метод с `@PreDestroy`.
2. `destroy` — `DisposableBeanAdapter` вызывает `DisposableBean.destroy()`.

---

## 7. Примеры из рабочего проекта по фазам

На собеседовании часто просят пример из реального проекта для конкретной фазы. Таблица связывает каждую фазу с типичной задачей бизнес-приложения на Spring Boot.

| Фаза | Пример из рабочего проекта |
|---|---|
| `BeanDefinition` и `BeanFactoryPostProcessor` | `@ConditionalOnProperty(name = "app.kafka.enabled")` решает, регистрировать ли `OrderEventsConsumer`. На тестовом стенде без Kafka определение **bean** не появляется. `PropertySourcesPlaceholderConfigurer` подставляет `${PAYMENT_URL}` из переменной окружения. |
| Конструктор | `OrderService` получает `OrderRepository` и `PaymentClient` через конструктор в поля `final`. В конструкторе нельзя обращаться к базе: **proxy** ещё нет, транзакции не будет. |
| Внедрение в поля и `@Value` | Поле `@Value("${payment.retry.max-attempts:3}") int maxAttempts` заполняется после конструктора. |
| `Aware` | `ReportService` реализует `ApplicationContextAware` и при каждом вызове берёт из контекста **bean** с `scope = prototype`, например новый `ReportBuilder` на каждый отчёт. |
| `postProcessBeforeInitialization` | `ConfigurationPropertiesBindingPostProcessor` заполняет `PaymentGatewayProperties` из `application.yml` и проверяет `@Validated` (нужен `spring-boot-starter-validation`). Пустой `url` останавливает старт приложения. |
| `@PostConstruct` | `CurrencyDirectory` загружает справочник валют из базы в `Map<String, Currency>`. `PaymentStrategyRegistry` превращает внедрённый `List<PaymentStrategy>` в `Map<PaymentType, PaymentStrategy>` и падает, если для типа `CARD` нет стратегии. `@Transactional` в `@PostConstruct` не работает. |
| `afterPropertiesSet()` | Обычно это код фреймворка: `LocalContainerEntityManagerFactoryBean` поднимает Hibernate, `FlywayMigrationInitializer` выполняет миграции. В прикладном коде вместо него пишут `@PostConstruct`. |
| custom init-method | Сторонний SFTP-клиент без аннотаций Spring объявляют как `@Bean(initMethod = "connect", destroyMethod = "disconnect")`. |
| `postProcessAfterInitialization` | `OrderService` с `@Transactional` получает транзакционный **proxy**. `NotificationService` с `@Async` получает **proxy**, который отправляет письмо в отдельном потоке. `TariffService` с `@Cacheable` получает **proxy** с кэшем. |
| После создания всех singleton | Метод с `@EventListener(ApplicationReadyEvent.class)` вызывает транзакционный `CacheWarmupService.warmUp()` другого **bean**: **proxy** уже готов, транзакция работает. |
| `SmartLifecycle` | Встроенный Tomcat и контейнеры слушателей Kafka (`@KafkaListener`) стартуют по фазам и останавливаются в обратном порядке. При `server.shutdown=graceful` Tomcat дожидается текущих запросов. |
| Уничтожение | `@PreDestroy` в `AuditBuffer` сбрасывает накопленные записи аудита в базу и закрывает `ExecutorService`. Пул HikariCP закрывается методом `close()`, который Spring находит у `@Bean` автоматически. |

---

## 8. Транзакция на запросе

Три клиента одновременно вызывают `AccountService.findById`. В JFR у каждого вызова четыре события:

1. `TX methodEnter` — стек `TransactionInterceptor.invoke` → `TransactionAspectSupport.invokeWithinTransaction` → сам метод. Поток **virtual**.
2. `TX beforeCommit` — `AbstractPlatformTransactionManager.processCommit`, транзакция `readOnly`.
3. `TX afterCommit`.
4. `TX afterCompletion committed`.

Без **proxy** из фазы after этого стека не было бы. `TransactionInterceptor` никто не вызывает вручную: его добавил **advisor**, который `InfrastructureAdvisorAutoProxyCreator` нашёл для `@Transactional`.

---

## 9. Виртуальные потоки трёх клиентов

`ConcurrentAccountRequests` создаёт фабрику `Thread.ofVirtual().name("user-", 1)` и передаёт её в `Executors.newThreadPerTaskExecutor`.

В записи три события `VIRTUAL start` для `user-1`, `user-2`, `user-3`. Сразу после них идут три `TX methodEnter` с `id=1`, `id=2`, `id=3`.

Ответ в консоли:

```text
[demo] user-1  GET /accounts/1  200  {"id":1,"ownerName":"Ann Smith","balance":1000.00}
[demo] user-2  GET /accounts/2  200  {"id":2,"ownerName":"Bob Jones","balance":250.50}
[demo] user-3  GET /accounts/3  200  {"id":3,"ownerName":"Carol Lee","balance":75.00}
```

Стартовые **callbacks** **bean** выполняются на **platform**-потоке, который запускает Spring. Запросы уже выполняются на **virtual**-потоках.

---

## 10. Как запускать

### 10.1. PostgreSQL

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr/src/main/resources/docker-lifecycle-jfr
cp .env.example .env
docker compose up -d
docker exec lifecycle-jfr-postgres pg_isready -U app -d lifecycle_jfr
```

База `lifecycle_jfr`, пользователь `app`, пароль `app`, порт хоста **5436**. Таблицы создаёт Flyway при старте приложения, а не init-скрипт Docker.

### 10.2. Приложение

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun
```

На Windows без WSL выполните `gradlew.bat bootRun` из той же папки. Из IntelliJ IDEA запускайте конфигурацию `LifecycleJfrApplication`.

После строки `Started LifecycleJfrApplication` в консоли появятся блоки `[bpp]`, `[proxy]`, `[demo]` и `=== JFR: жизненный цикл бина ===`. Приложение продолжает слушать `http://127.0.0.1:8086`. Повторить запрос вручную:

```bash

curl http://127.0.0.1:8086/accounts/1
```

Если порт 8086 занят, запустите на другом порту:

```bash

./gradlew bootRun --args="--server.port=8087"
```

Остановка: `Ctrl+C`. При выходе в консоли ещё раз появятся `preDestroy` и `destroy`.

### 10.3. Повторно напечатать запись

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

---

## 11. Как смотреть самому

### 11.1. Консоль: `[lifecycle]`, `[bpp]`, `[proxy]`, `[tx]`

| Префикс | Когда появляется | Что искать |
|---|---|---|
| `[lifecycle]` | во время старта, в момент **callback** | порядок шагов каждого **bean** |
| `[bpp]` | после `Started` | позиция собственного BPP и `CommonAnnotationBeanPostProcessor` |
| `[proxy]` | после `Started` | какие **bean** стали **proxy** и какие у них **advisors** |
| `[tx]` | на HTTP-запросе | фазы транзакции, поток **virtual** |

Для `accountService` строки `[lifecycle]` идут в таком порядке: `constructor` → `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` → `postConstruct` → `afterPropertiesSet` → `postProcessAfterInitialization` с `aopProxy=`.

Для `jdbcTemplate` строки `postProcessBeforeInitialization` и `postProcessAfterInitialization` идут без пометки `aopProxy=`. Это значит, что **bean** прошёл через BPP без изменений.

### 11.2. Файл `.jfr` и фильтр

Печать делит события на четыре группы:

- `STARTUP` — фазы контейнера и `instantiate` нужных **bean**;
- `BEAN` — **callbacks** жизненного цикла;
- `VIRTUAL` — только потоки `user-*`;
- `TX` — транзакция `findById`.

Под строками `BEAN` и `TX` напечатаны кадры стека из пакетов `org.springframework` и `com.example.lifecycle`. По ним видно, какой класс контейнера выполнил шаг: `AbstractAutowireCapableBeanFactory.doCreateBean`, `InitDestroyAnnotationBeanPostProcessor`, `TransactionInterceptor`.

События `STARTUP` с `instantiate` отсортированы по началу шага. Внешний **bean** (`accountController`) начинает создаваться раньше своих зависимостей, поэтому в блоке `STARTUP` контроллер может стоять выше `dataSource`. Настоящий порядок **callbacks** показывает блок `BEAN`: сначала `dataSource`, потом Flyway, потом репозиторий, потом сервис.

Условие записи задано в двух местах:

1. `LifecycleRecording.start` включает только перечисленные типы событий и не включает GC, сэмплы CPU и загрузку классов.
2. `LifecycleTraceProcessor` и `PrintLifecycleRecording` отбрасывают служебные **bean** Spring Boot: health, metrics, properties.

### 11.3. Java Mission Control

Откройте `lifecycle-jfr/build/lifecycle.jfr` в Java Mission Control (JMC). События Spring лежат в категории **Spring Application**, события проекта — в **Lifecycle Demo**. Если событий не видно, в Event Browser включите типы `Bean lifecycle step` и `Account transaction`.

---

## 12. Практическое задание

Запустите приложение по разделу 10 и дождитесь блока `=== JFR: жизненный цикл бина ===`.

Ответьте на вопросы по своему выводу. Ответы из этого документа не переписывайте: найдите строки в консоли.

1. В блоке `BEAN` выпишите шаги `accountService` по порядку. **Proxy** `AccountService$$SpringCGLIB$$0` появляется до `@PostConstruct` или после? Какой BPP из списка `[bpp]` его создал?
2. Найдите строки `[lifecycle]` для `jdbcTemplate` и `accountRepository`. Оба **bean** прошли через `postProcessAfterInitialization`. Почему `accountRepository` стал **proxy**, а `jdbcTemplate` нет? Ответ подтвердите строками `[proxy]`.
3. Уберите `@Repository` с `AccountRepository` и поставьте `@Component`. Запустите снова. Каким стал класс `accountRepository` в строке `[proxy]`, и какой BPP перестал его оборачивать?
4. Найдите `STARTUP  spring.beans.instantiate` для `dataSource`. Какой метод автоконфигурации стоит в стеке как первый заказчик этого **bean**?
5. В `application.yml` задайте `lifecycle.demo.users: 2` и запустите снова. Сколько строк `VIRTUAL start` получилось, и какие `id` у событий `TX methodEnter`?

После задания верните `@Repository` и `users: 3`.
