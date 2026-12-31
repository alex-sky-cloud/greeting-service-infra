# Шаг 5. populateBean

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 5. Затем выполните практическое задание в этом файле.

После шага 4 объект уже создан, но зависимости не из конструктора ещё не подставлены. Шаг 5 заполняет поля и setter-методы с `@Autowired`, `@Inject`, `@Value` и `@Resource`.

Метод вызывают только обработчики `InstantiationAwareBeanPostProcessor`. Обычный **BeanPostProcessor** без этого интерфейса в `populateBean` не попадает. В проекте `LifecycleTraceProcessor` реализует `InstantiationAwareBeanPostProcessor`, поэтому в журнале есть строка `populateBean`.

Поле с `@Value` в конструкторе шага 4 ещё не заполнено. Для `int` там значение по умолчанию `0`.

В конспекте ошибка — `PaymentClient` читает `@Value` в конструкторе. В проекте этот ошибочный класс — `PaymentRetryFieldProbe`. Правильный `PaymentClient` в проекте совпадает с конспектом: число попыток приходит аргументом конструктора из уже заполненного `PaymentRetryProperties`.

`ConfigurationPropertiesBindingPostProcessor` записывает значения из `application.yml` на шаге 7, в `postProcessBeforeInitialization`. Это не шаг 5: обработчик — обычный **BeanPostProcessor**, а не `InstantiationAwareBeanPostProcessor`. Так заполняются `PaymentRetryProperties`, `DemoProperties` и `StartupProperties`. Конструктор зависимого объекта вызывается только после этого.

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

## Демонстрационные свойства `DemoProperties` и `StartupProperties`

Класс `DemoConfiguration` регистрирует эти два класса через `@EnableConfigurationProperties`. Обычный запуск, без `--args`.

1. Найдите `[lifecycle] constructor  bean=demoProperties`.
2. Найдите `[lifecycle] populateBean  bean=demoProperties`.
3. Найдите `[lifecycle] setUsers  bean=demoProperties`.
4. Найдите сразу после setter-строк `[lifecycle] postProcessBeforeInitialization  bean=demoProperties`.
5. То же для `startupProperties`: `constructor`, затем `populateBean`, затем `setReports`, затем `postProcessBeforeInitialization`.

Что должно быть видно.

  - `constructor bean=demoProperties` с `users=0` — шаг 4, в поле ещё значение по умолчанию из класса.
  - `populateBean bean=demoProperties` — шаг 5, `setUsers` ещё нет.
  - `setUsers ... users=3`, затем `postProcessBeforeInitialization` — шаг 7, `ConfigurationPropertiesBindingPostProcessor` записал блок `lifecycle.demo` из `application.yml`.
  - `constructor bean=startupProperties` с пустыми списками — шаг 4.
  - `setReports` с ключами `PRACTICE` и `BEAN_POST_PROCESSOR_CHAIN`, затем `postProcessBeforeInitialization` — шаг 7, обработчик записал блок `lifecycle.startup`.

Те же шаги есть в JFR в блоке `BEAN`. Повторная печать:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew printLifecycleJfr
```
