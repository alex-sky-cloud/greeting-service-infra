# Шаг 4. Instantiation

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 4. Затем выполните практическое задание в этом файле.

На шаге 4 в памяти впервые появляется Java-объект **bean**. Контейнер берёт **BeanDefinition** и вызывает конструктор или фабричный метод `@Bean`. Зависимости из конструктора сразу попадают в `final`-поля.

**Proxy** у этого объекта ещё нет: обёртка для `@Transactional` появится на шаге 9. Вызов `this.findById(...)` из конструктора идёт в сам объект, транзакция не открывается.

Зависимости, которые контейнер уже успел создать, в конструктор могут прийти уже как **proxy**: репозиторий создали раньше сервиса и на шаге 9 обернули.

Объект `HikariDataSource` на этом шаге уже есть. **Connection pool** HikariCP при этом ещё не стартует: первый вызов `getConnection()` запустит его позже.

В конспекте ошибка — `this.loadOpenOrders()` из конструктора `OrderService`. Правильный `OrderService` и рабочий `AccountServiceImpl` в проекте в конструкторе только сохраняют зависимости. Ошибочный вызов смотрят на отдельный `AccountConstructorLoadProbe` со свойством `lifecycle.practice.constructor-load=constructor`.

## Обычный запуск

Обычный запуск: [как запускать](README.md).

1. Найдите `[lifecycle] constructor  bean=accountServiceImpl`.
2. Посмотрите деталь: какой тип у `AccountRepository`.
3. Сравните с `[lifecycle] constructor  bean=accountController`: какой тип у `AccountService`.

Что должно быть видно.

  - В конструктор сервиса уже передали **proxy** репозитория: репозиторий создали раньше.
  - В конструктор контроллера передали **proxy** сервиса: сервис к этому моменту уже прошёл шаг 9.

## Ошибочная реализация

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.constructor-load=constructor --server.port=8087"
```

1. Найдите `[lifecycle] constructor-load  bean=accountConstructorLoadProbe`.
2. Найдите `[tx] methodEnter  method=AccountConstructorLoadProbe.findById` сразу после конструктора.
3. Посмотрите `txActive` у этой строки. Поток должен быть `platform`.

Что должно быть видно.

  - `txActive=false`.
  - Строк `beforeCommit` для этого вызова нет: `TransactionInterceptor` не работал.

## Правильная реализация

```bash

cd /mnt/d/Project_infra/greeting-service-infra/lifecycle-jfr
./gradlew bootRun --args="--lifecycle.practice.constructor-load=ready --server.port=8087"
```

1. Найдите `[lifecycle] applicationReady  bean=accountReadyLoad`.
2. Найдите `[tx] methodEnter` с `txActive=true` рядом с этой строкой.

Что должно быть видно.

  - Вызов идёт после шага 9 и после `ApplicationReadyEvent`.
  - Вызов попадает в **proxy**, транзакция открывается.
