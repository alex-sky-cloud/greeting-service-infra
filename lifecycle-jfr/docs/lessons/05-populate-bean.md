# Шаг 5. populateBean

После шага 4 объект уже создан, но зависимости не из конструктора ещё не подставлены. Шаг 5 заполняет поля и setter-методы с `@Autowired`, `@Inject`, `@Value` и `@Resource`.

Метод вызывают только обработчики `InstantiationAwareBeanPostProcessor`. Обычный **BeanPostProcessor** без этого интерфейса в `populateBean` не попадает. В проекте `LifecycleTraceProcessor` реализует `InstantiationAwareBeanPostProcessor`, поэтому в журнале есть строка `populateBean`.

Поле с `@Value` в конструкторе шага 4 ещё не заполнено. Для `int` там значение по умолчанию `0`.

В конспекте ошибка — `PaymentClient` читает `@Value` в конструкторе. В проекте это `PaymentRetryFieldProbe`. Правильный путь: число попыток приходит аргументом конструктора из уже заполненного `PaymentRetryProperties` с `@ConfigurationProperties`.

## Обычный запуск

Обычный запуск: [как запускать](README.md).

1. Для `accountServiceImpl` выпишите порядок строк `[lifecycle]`: `constructor`, затем `populateBean`, затем `setBeanName`.
2. Убедитесь, что `populateBean` стоит между конструктором и **Aware**.

Что должно быть видно.

  - Конструктор — шаг 4, `populateBean` — шаг 5, `setBeanName` — шаг 6.

## Ошибочная реализация

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.value=field --server.port=8087"
```

Что должно быть видно.

  - Приложение не стартует.
  - В стеке `IllegalStateException`: «Число попыток должно быть положительным».
  - В `application.yml` задано `payment.retry.max-attempts: 3`. Конструктор увидел `0`, потому что `@Value` срабатывает на шаге 5.

## Правильная реализация

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.value=properties --server.port=8087"
```

1. Найдите `[lifecycle] constructor  bean=paymentRetryConstructorProbe`.
2. Посмотрите деталь `maxAttempts`.

Что должно быть видно.

  - `maxAttempts=3`.
  - Значение пришло из уже заполненного `PaymentRetryProperties`, а не из поля с `@Value`.
