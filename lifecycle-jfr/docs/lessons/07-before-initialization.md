# Шаг 7. postProcessBeforeInitialization

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 7. Затем выполните практическое задание в этом файле.

На шаге 7 контейнер берёт созданный и заполненный **bean** и по очереди передаёт его каждому обработчику из рабочего списка, вызывая `postProcessBeforeInitialization`. Зависимости уже внедрены. Методов `afterPropertiesSet()` и custom init-method ещё нет. **Proxy** для `@Transactional` ещё нет.

Проход через список не значит, что каждый обработчик меняет объект. Большинство проверяет тип или аннотации и возвращает тот же объект.

На этом шаге работают два важных обработчика.

`ApplicationContextAwareProcessor` вызывает **Aware**-методы уровня контекста: `setEnvironment()`, `setResourceLoader()`, `setApplicationEventPublisher()`, `setApplicationContext()`. В проекте у сервиса это видно как `setApplicationStartup`.

`CommonAnnotationBeanPostProcessor` вызывает метод с `@PostConstruct`. Этот обработчик стоит ближе к концу списка, потому что реализует `MergedBeanDefinitionPostProcessor`. Поэтому собственный `LifecycleTraceProcessor` видит объект раньше `@PostConstruct`.

В журнале для `accountServiceImpl` порядок такой: `setBeanName` → `setApplicationStartup` → `postProcessBeforeInitialization` собственного обработчика → `postConstruct`. Строка `postConstruct` относится к шагу 7, не к шагу 8.

## Задание

Обычный запуск: [как запускать](README.md).

1. Найдите `[lifecycle] postProcessBeforeInitialization  bean=accountServiceImpl`.
2. Найдите ту же строку для `jdbcTemplate` и для `dataSource`.
3. Сразу после before у сервиса найдите `[lifecycle] postConstruct`.
4. Сравните тип в строке before с типом в `postProcessAfterInitialization`.

## Что должно быть видно

  - Через шаг 7 проходят и прикладные, и инфраструктурные **bean**.
  - У `accountServiceImpl` тип на шаге 7 — `AccountServiceImpl`, без `$$SpringCGLIB$$0`.
  - `@PostConstruct` стоит после `postProcessBeforeInitialization` собственного обработчика и до `afterPropertiesSet`.

Дополнительно по конспекту.

1. Найдите `[lifecycle] constructor  bean=currencyDirectory` и тип `CurrencyRepository` в детали: это уже **proxy**.
2. Найдите `[lifecycle] postConstruct  bean=currencyDirectory` и `codes=[RUB, USD]`.
3. Найдите `[lifecycle] postConstruct  bean=paymentStrategyRegistry`.
4. Найдите `[lifecycle] setUrl  bean=paymentGatewayProperties`.

## Демонстрационные свойства `DemoProperties` и `StartupProperties`

Класс `DemoConfiguration` регистрирует эти два класса. Их заполняет `ConfigurationPropertiesBindingPostProcessor` на шаге 7.

1. Найдите `[lifecycle] constructor  bean=demoProperties` и `users=0`.
2. Найдите `[lifecycle] setUsers  bean=demoProperties` и `users=3`.
3. Сразу после setter-строк найдите `[lifecycle] postProcessBeforeInitialization  bean=demoProperties`.
4. Найдите `[lifecycle] constructor  bean=startupProperties` с пустыми списками.
5. Найдите `[lifecycle] setReports  bean=startupProperties` с ключами `PRACTICE` и `BEAN_POST_PROCESSOR_CHAIN`.
6. Сразу после `setReports` и `setProxiedBeans` найдите `[lifecycle] postProcessBeforeInitialization  bean=startupProperties`.

Что должно быть видно.

  - Конструктор — шаг 4: yaml ещё не в полях.
  - Setter-методы идут на шаге 7, внутри `postProcessBeforeInitialization()` обработчика `ConfigurationPropertiesBindingPostProcessor`.
  - Строка `postProcessBeforeInitialization` собственного `LifecycleTraceProcessor` стоит сразу после этих setter-методов: этот обработчик в списке позже.

Ошибка без адреса шлюза:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--payment.gateway.url= --server.port=8087"
```

Что должно быть видно.

  - Приложение не стартует: `@NotBlank` на `url` срабатывает на шаге 7 у `PaymentGatewayProperties`.
