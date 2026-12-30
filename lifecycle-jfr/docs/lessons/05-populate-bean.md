# Шаг 5. populateBean

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 5. Затем выполните практическое задание в этом файле.

После шага 4 объект уже создан, но зависимости не из конструктора ещё не подставлены. Шаг 5 заполняет поля и setter-методы с `@Autowired`, `@Inject`, `@Value` и `@Resource`.

Метод вызывают только обработчики `InstantiationAwareBeanPostProcessor`. Обычный **BeanPostProcessor** без этого интерфейса в `populateBean` не попадает. В проекте `LifecycleTraceProcessor` реализует `InstantiationAwareBeanPostProcessor`, поэтому в журнале есть строка `populateBean`.

Поле с `@Value` в конструкторе шага 4 ещё не заполнено. Для `int` там значение по умолчанию `0`.

В конспекте ошибка — `PaymentClient` читает `@Value` в конструкторе. В проекте этот ошибочный класс — `PaymentRetryFieldProbe`. Правильный `PaymentClient` в проекте совпадает с конспектом: число попыток приходит аргументом конструктора из уже заполненного `PaymentRetryProperties`.

`ConfigurationPropertiesBindingPostProcessor` записывает значения из `application.yml` на шаге 7 объекта `PaymentRetryProperties`, в `postProcessBeforeInitialization`. Это не шаг 5: обработчик — обычный **BeanPostProcessor**, а не `InstantiationAwareBeanPostProcessor`. Конструктор `PaymentRetryConstructorProbe` (шаг 4 зависимого объекта) вызывается только после этого.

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

Аргумент `--payment.retry.max-attempts=7` нужен, чтобы отличить значение из **Environment** от значения по умолчанию 3 в поле класса.

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.value=properties --payment.retry.max-attempts=7 --server.port=8087"
```

1. Найдите строки `[lifecycle]` с `bean=paymentRetryProperties`.
2. Найдите `[lifecycle] constructor  bean=paymentRetryConstructorProbe`.
3. Сверьте порядок этих строк.

Что должно быть видно.

  - `constructor bean=paymentRetryProperties` с `maxAttempts=3` — шаг 4 объекта настроек, в поле ещё значение по умолчанию.
  - `populateBean bean=paymentRetryProperties` — шаг 5, `setMaxAttempts` ещё нет.
  - `setMaxAttempts ... maxAttempts=7`, затем `postProcessBeforeInitialization` — шаг 7, `ConfigurationPropertiesBindingPostProcessor` записал значение из **Environment**.
  - Затем `constructor bean=paymentRetryConstructorProbe` с `maxAttempts=7` — шаг 4 зависимого объекта. Чтение `application.yml` уже произошло.

Дополнительно по конспекту в обычном запуске.

1. Найдите `[lifecycle] constructor  bean=paymentClient` после `setMaxAttempts` у `paymentRetryProperties`.
2. Сверьте, что в детали `maxAttempts` уже не 0.

Те же шаги есть в JFR в блоке `BEAN`. Повторная печать:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew printLifecycleJfr
```
