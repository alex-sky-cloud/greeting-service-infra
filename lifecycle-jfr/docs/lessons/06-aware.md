# Шаг 6. Aware

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 6. Затем выполните практическое задание в этом файле.

Иногда **bean** нужен не другой **bean**, а сведения о себе и о фабрике. На шаге 6 метод `invokeAwareMethods` вызывает три метода по порядку:

1. `setBeanName()` из `BeanNameAware`.
2. `setBeanClassLoader()` из `BeanClassLoaderAware`.
3. `setBeanFactory()` из `BeanFactoryAware`.

Интерфейсы уровня контекста на шаге 6 не вызываются: `ApplicationContextAware`, `EnvironmentAware`, `ResourceLoaderAware`, `ApplicationEventPublisherAware`, `MessageSourceAware`. Их обслуживает `ApplicationContextAwareProcessor` уже на шаге 7.

**Proxy** для `@Transactional` на шагах 4–6 ещё нет.

## Задание

Обычный запуск: [как запускать](README.md).

1. Найдите `[lifecycle] setBeanName  bean=accountServiceImpl`.
2. Сразу после него найдите `[lifecycle] setApplicationStartup`.
3. В JFR под этими событиями `BEAN` посмотрите стек.

## Что должно быть видно

  - `setBeanName` идёт после `populateBean` и до `postProcessBeforeInitialization`.
  - `setApplicationStartup` вызывает `ApplicationContextAwareProcessor` уже в шаге 7, в фазе before.

Дополнительно по конспекту.

1. Найдите `[lifecycle] setBeanName  bean=orderOutboxWorker` и `name=orderOutboxWorker`.
2. После `ApplicationReadyEvent` найдите `[lifecycle] processBatch  bean=orderOutboxWorker`.

Что должно быть видно.

  - Имя в журнал попало с шага 6, его не записывали строкой в коде.
