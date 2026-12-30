# Шаг 8. Init

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 8. Затем выполните практическое задание в этом файле.

Шаг 8 — метод `invokeInitMethods`. Контейнер вызывает сначала `afterPropertiesSet()`, если класс реализует `InitializingBean`, затем custom init-method из `@Bean(initMethod = "...")`.

Метод с `@PostConstruct` сюда не входит: его уже вызвал `CommonAnnotationBeanPostProcessor` на шаге 7.

Примеры из проекта.

`JdbcTemplate` наследует `JdbcAccessor`, а `JdbcAccessor` реализует `InitializingBean`. В `afterPropertiesSet()` он может заранее создать транслятор исключений SQL. По умолчанию `lazyInit = true`, поэтому транслятор появится при первом `SQLException`.

`FlywayMigrationInitializer` тоже реализует `InitializingBean`. В `afterPropertiesSet()` Flyway выполняет миграции. Поэтому строки миграций стоят между before и after этого **bean**.

`LocalContainerEntityManagerFactoryBean` в `afterPropertiesSet()` поднимает Hibernate. Строки Hibernate стоят между before и after `entityManagerFactory`.

## Задание

Обычный запуск: [как запускать](README.md).

1. Для `accountServiceImpl` найдите `postConstruct` (это ещё шаг 7), затем `afterPropertiesSet` (это шаг 8).
2. Для `flywayInitializer` найдите `postProcessBeforeInitialization`, затем строки Flyway в журнале, затем `postProcessAfterInitialization`.
3. Для `entityManagerFactory` найдите строки Hibernate между before и after.

## Что должно быть видно

  - У сервиса `@PostConstruct` проверяет строку счёта `id = 1`: миграции Flyway уже прошли.
  - Миграции выполняет `afterPropertiesSet()` у `flywayInitializer`, поэтому они стоят между before и after этого **bean**.
  - `afterPropertiesSet` у сервиса идёт после `postConstruct` и до `postProcessAfterInitialization`.

Дополнительно по конспекту: `CurrencyRateProvider`.

1. Найдите `[lifecycle] postConstruct  bean=currencyRateProvider` — это ещё шаг 7, метод `validateSettings`.
2. Сразу после него `[lifecycle] afterPropertiesSet  bean=currencyRateProvider`.
3. Затем `[lifecycle] startRefresh  bean=currencyRateProvider` — `initMethod` из `@Bean`.

Что должно быть видно.

  - Порядок трёх строк совпадает с конспектом: `@PostConstruct`, затем `afterPropertiesSet()`, затем `startRefresh`.
