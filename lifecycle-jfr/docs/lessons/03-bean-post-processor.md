# Шаг 3. Регистрация BeanPostProcessor

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 3. Затем выполните практическое задание в этом файле.

На шаге 3 контейнер создаёт объекты **BeanPostProcessor** и складывает их в рабочий список внутри `DefaultListableBeanFactory`. Сами обработчики создаются раньше прикладных **bean** и другими **BeanPostProcessor** не обрабатываются: **proxy** у них нет. Даже `@Transactional` на методе собственного обработчика транзакцию не откроет.

Обработчики с интерфейсом `Ordered` Spring создаёт одной группой: сначала объекты всей группы, потом разом добавляет их в рабочий список. В той же группе стоит создатель транзакционных **proxy**. Группу задаёт интерфейс `Ordered`, не аннотация `@Order`.

Если собственный обработчик из группы `Ordered` требует сервис в конструкторе, Spring создаёт этот сервис слишком рано: создатель **proxy** ещё не в списке. В контейнере остаётся исходный объект, `@Transactional` не работает. Сообщение `WARN ... is not eligible for getting processed by all BeanPostProcessors` значит только то, что Spring не гарантирует обработку всеми **BeanPostProcessor**. Без интерфейса `Ordered` **proxy** у сервиса может сохраниться, а `WARN` всё равно будет.

Как сделать правильно: в конструктор передают `ObjectProvider<AccountService>`, а не сам сервис. `ObjectProvider` — интерфейс отложенного получения **bean**. Это не **bean**, а объект-поставщик `DefaultListableBeanFactory$DependencyObjectProvider`.

Обработчик работает в двух местах, это два разных метода.

Первый случай — шаг 9 каждого **bean**. Spring вызывает `postProcessAfterInitialization`. Обработчик кладёт `beanName` в список `startedBeanNames` и больше ничего не делает.

Второй случай — после шагов 4–9 у всех **bean**. Интерфейс `SmartInitializingSingleton` даёт метод `afterSingletonsInstantiated()`. Spring вызывает его сам, один раз. Обработчик один раз вызывает `getObject()` и получает **proxy** сервиса: в **ApplicationContext** лежит **proxy**, не исходный объект.

Решение обернуть принял создатель транзакционных **proxy** на шаге 9: на методе сервиса есть `@Transactional`. Без этой аннотации **proxy** не создаётся. Отдельного **BeanDefinition** у **proxy** нет: на шаге 2 сканирование создало один **BeanDefinition** класса сервиса. По нему Spring на шагах 4–8 создал обычный объект в куче. На шаге 9 в карту **bean** кладётся **proxy**. Исходный объект не удаляют: внутри **proxy** на него указывает **target**.

В конспекте это `OrderAuditBeanPostProcessor` и `OrderService`. В проекте этот правильный вариант включён всегда: `OrderAuditBeanPostProcessor` получает `ObjectProvider<OrderService>`. Ошибку конструктора и исправление через **ObjectProvider** по-прежнему можно включить свойством `lifecycle.practice.bpp` на `AccountService`. Третий вариант конспекта — поле с `@Lazy` — включает `lifecycle.practice.bpp=lazy`.

## Обычный запуск

Обычный запуск: [как запускать](README.md).

1. Найдите блок `=== BeanPostProcessor: порядок вызова ===`.
2. Найдите номер `AnnotationAwareAspectJAutoProxyCreator`.
3. Найдите номер `LifecycleTraceProcessor`.
4. Найдите `[practice] singleton accountServiceImpl` и строку `[proxy] accountServiceImpl`.

Что должно быть видно.

  - Создатель **auto-proxy** стоит в списке раньше собственного обработчика.
  - В контейнере лежит **proxy** `AccountServiceImpl$$SpringCGLIB$$0`, `advised=true`.
  - Строка `[proxy]` печатает `target=...AccountServiceImpl`: исходный объект внутри **proxy** есть.

Дополнительно по конспекту.

1. Найдите `[lifecycle] constructor  bean=orderAuditBeanPostProcessor` и слова `ObjectProvider, OrderService ещё нет`.
2. Найдите `[practice] singleton orderService` с `advised=true`.
3. Найдите `[lifecycle] afterSingletonsInstantiated  bean=orderAuditBeanPostProcessor` и `service=OrderService$$SpringCGLIB$$0`.

## Ошибочная реализация

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.bpp=early --server.port=8087"
```

1. Найдите `WARN` со словами `is not eligible for getting processed by all BeanPostProcessors`.
2. Найдите `[lifecycle] constructor  bean=earlyAccountAuditBeanPostProcessor` и тип `AccountService`.
3. Найдите `[practice] singleton accountServiceImpl`.
4. Найдите `[proxy] accountServiceImpl`.
5. Вызовите `curl http://127.0.0.1:8087/accounts/1` и найдите `[tx] methodEnter` с `txActive`.

Что должно быть видно.

  - Тип в конструкторе обработчика — `AccountServiceImpl`, без `$$SpringCGLIB$$0`.
  - `advised=false`: в контейнере лежит сам объект, не **proxy**.
  - `txActive=false`: вызов не прошёл через **proxy**, транзакция не открылась.
  - `WARN` есть, и в этом запуске **proxy** действительно не создан.

## Правильная реализация

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.bpp=provider --server.port=8087"
```

1. Найдите конструктор `providerAccountAuditBeanPostProcessor`: в детали написано, что передан **ObjectProvider**.
2. Снова посмотрите `[practice] singleton accountServiceImpl` и `[proxy] accountServiceImpl`.
3. Снова вызовите `curl http://127.0.0.1:8087/accounts/1`.

Что должно быть видно.

  - На шаге 3 сервис не создаётся: конструктору нужен только объект-поставщик.
  - Позже в контейнере лежит **proxy**, `advised=true`, **target** — `AccountServiceImpl`.
  - `txActive=true`.

## Вариант с @Lazy

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.bpp=lazy --server.port=8087"
```

1. Найдите `[lifecycle] constructor  bean=lazyOrderAuditBeanPostProcessor` и `@Lazy, OrderService ещё нет`.
2. Найдите `[practice] singleton orderService` с `advised=true`.
3. Найдите `service=OrderService$$SpringCGLIB$$0` у `afterSingletonsInstantiated`.

Что должно быть видно.

  - На шаге 3 в поле лежит заглушка, не `OrderService`.
  - К вызову `recordComponentStart` в контейнере уже **proxy**.
