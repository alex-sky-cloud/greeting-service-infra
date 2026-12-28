# Шаг 7. postProcessBeforeInitialization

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
