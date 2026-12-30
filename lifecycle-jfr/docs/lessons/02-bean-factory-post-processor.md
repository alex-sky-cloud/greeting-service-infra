# Шаг 2. BeanFactoryPostProcessor

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 2. Затем выполните практическое задание в этом файле.

После шага 1 `AbstractApplicationContext.refresh()` вызывает обработчики определений в две очереди.

Очередь 1. `ConfigurationClassPostProcessor` реализует `BeanDefinitionRegistryPostProcessor`. Он читает `@Configuration`, `@ComponentScan`, `@Import`, `@Bean`, сканирует пакеты и регистрирует новые **BeanDefinition** прикладных классов. Объектов этих классов всё ещё нет.

Очередь 2. Обычные **BeanFactoryPostProcessor** только меняют уже готовые определения. `PropertySourcesPlaceholderConfigurer` подставляет значения вместо `${...}`. Новые **BeanDefinition** здесь не добавляются.

Подмена CGLIB на этом шаге касается только **BeanDefinition** классов с `@Configuration(proxyBeanMethods = true)`, в том числе класса с `@SpringBootApplication`. `ConfigurationClassPostProcessor` создаёт класс-наследник через CGLIB и записывает его в тот же **BeanDefinition**. Объект подкласса и AOP-**proxy** на шаге 2 не создаются.

У классов с `@Service`, `@Component`, `@Repository` и `@RestController` **BeanDefinition** сохраняет исходный класс. AOP-**proxy** такой класс может получить только на шаге 9: это уже другой объект, внутри него лежит исходный.

## Задание

Обычный запуск: [как запускать](README.md).

1. Найдите строки `[practice] BeanDefinition`.
2. Сравните `dataSourceProbeConfig` и `accountServiceImpl`.
3. Найдите `[lifecycle] constructor  bean=dataSourceProbeConfig`.
4. В JFR найдите `STARTUP  spring.beans.instantiate` для `dataSourceProbeConfig` и посмотрите стек.

## Что должно быть видно

  - У `dataSourceProbeConfig` в **BeanDefinition** уже класс `DataSourceProbeConfig$$SpringCGLIB$$0`.
  - У `accountServiceImpl` в **BeanDefinition** исходный класс `AccountServiceImpl`.
  - Конструктор конфигурации печатает тип подкласса: объект появился только на шаге 4, класс для конструктора контейнер взял из **BeanDefinition**.
  - Класс с `@Service` на шаге 2 не подменяют.
