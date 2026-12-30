# Практические уроки: одиннадцать шагов жизненного цикла bean

Каждый шаг конспекта «Жизненный цикл bean в Spring + только Spring» — отдельный урок. Сначала прочитайте теорию этого шага в конспекте, затем выполните практическое задание в файле урока. Задания выполняются в проекте `lifecycle-jfr`. Для обычных шагов достаточно одного запуска и строк в консоли. Для ошибок разработчиков запуск идёт дважды: сначала ошибочный вариант, затем правильный.

Шаги 1–3 работают с **BeanDefinition**. Шаги 4–9 создают один Java-объект и, если нужно, кладут в контейнер **proxy**. Шаги 10–11 относятся ко всему **ApplicationContext**, а не к одному **bean**.

Обычный запуск не включает ошибочные сценарии. Их включают свойства `lifecycle.practice.*`.

## Уроки

1. [BeanDefinition](01-bean-definition.md) — старт **ApplicationContext**, в реестре только конфигурация.
2. [BeanFactoryPostProcessor](02-bean-factory-post-processor.md) — сканирование и правка **BeanDefinition**.
3. [Регистрация BeanPostProcessor](03-bean-post-processor.md) — рабочий список обработчиков и **ObjectProvider**.
4. [Instantiation](04-instantiation.md) — конструктор, **proxy** ещё нет.
5. [populateBean](05-populate-bean.md) — поля и setter-методы.
6. [Aware](06-aware.md) — имя, **ClassLoader**, **BeanFactory**.
7. [postProcessBeforeInitialization](07-before-initialization.md) — список **BeanPostProcessor** до init-методов, `@PostConstruct`.
8. [Init](08-init.md) — `afterPropertiesSet()` и custom init-method.
9. [postProcessAfterInitialization](09-after-initialization.md) — кто решает сделать **proxy** и куда девается исходный объект.
10. [Context ready](10-context-ready.md) — **SmartInitializingSingleton**, затем события контекста.
11. [Destroy](11-destroy.md) — `@PreDestroy`, затем `destroy()`.

## Как запускать и куда смотреть

PostgreSQL должен быть запущен. Каталог compose: `lifecycle-jfr/src/main/resources/docker-lifecycle-jfr`, порт хоста **5436**.

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr/src/main/resources/docker-lifecycle-jfr
docker compose up -d
docker exec lifecycle-jfr-postgres pg_isready -U app -d lifecycle_jfr
```

Приложение:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun
```

Дождитесь блока `=== JFR: жизненный цикл бина ===`. Приложение слушает `http://127.0.0.1:8086`. Остановка: `Ctrl+C`.

Повторно напечатать уже записанный файл:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew printLifecycleJfr
```

| Префикс | Что показывает |
|---|---|
| `[lifecycle]` | **callback** одного **bean**: конструктор, `populateBean`, **Aware**, BPP, `@PostConstruct`, destroy |
| `[practice]` | класс в **BeanDefinition** и класс singleton |
| `[bpp]` | порядок всех **BeanPostProcessor** |
| `[proxy]` | какой объект лежит в контейнере, класс **target** и **advisors** |
| `[tx]` | вход в метод с `@Transactional` и `txActive` |
| `STARTUP` | шаги `ApplicationStartup` в JFR: разбор конфигурации, `instantiate` |
| `BEAN` | те же **callback**, что `[lifecycle]`, плюс стек Spring |
| `WARN` | сервис создан раньше, чем собрался весь список **BeanPostProcessor** |

Свойства практики. Значение по умолчанию — `off`.

| Свойство | Значения | Зачем |
|---|---|---|
| `lifecycle.practice.bpp` | `off`, `early`, `provider`, `lazy` | ошибка шага 3, исправление через **ObjectProvider** или `@Lazy` |
| `lifecycle.practice.constructor-load` | `off`, `constructor`, `ready` | ошибка шага 4 и загрузка после `ApplicationReadyEvent` |
| `lifecycle.practice.value` | `off`, `field`, `properties` | ошибка шага 5 и `@ConfigurationProperties` |

Пример запуска с свойством:

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.bpp=early --server.port=8087"
```

После задания верните свойства в `off` или запустите без `--args`.
