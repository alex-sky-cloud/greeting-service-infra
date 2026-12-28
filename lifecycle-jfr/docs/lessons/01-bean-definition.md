# Шаг 1. BeanDefinition

На шаге 1 создаётся «голый» **ApplicationContext**. Внутри него уже есть хранилище определений: интерфейс **BeanDefinitionRegistry**, его реализует `DefaultListableBeanFactory`. Это само хранилище, а не обработчик `BeanDefinitionRegistryPostProcessor` с шага 2.

В реестр кладут **BeanDefinition** стартового класса с `@SpringBootApplication` и служебные определения Spring, среди них `ConfigurationClassPostProcessor`. Сканирования пакетов ещё нет: определений `AccountController`, `AccountServiceImpl` и репозиториев в реестре нет. Объектов прикладных классов в памяти нет.

## Задание

Обычный запуск: [как запускать](README.md).

1. Запустите приложение обычным `./gradlew bootRun`.
2. В блоке `=== JFR: жизненный цикл бина ===` найдите `STARTUP  spring.context.refresh`.
3. Найдите `STARTUP  spring.context.config-classes.parse`.
4. Найдите `STARTUP  spring.context.beandef-registry.post-process`.

## Что должно быть видно

  - `refresh` и разбор конфигурационных классов идут до `spring.beans.instantiate`.
  - Строк `[lifecycle] constructor` для прикладных **bean** в этот момент ещё нет: объектов в памяти нет.
