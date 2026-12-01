# Карта проекта multi-implementation-examples

## О чём документ

Документ — короткая карта проекта. Для каждого способа работы с несколькими реализациями одного интерфейса здесь указаны принцип и класс, где реализации собираются.

Все пакеты находятся в `src/main/java/com/example/multiimpl/`. В каждом пакете есть папки `domain`, `service`, `config` и `controller`. Сборку реализаций всегда выполняет класс с `@Configuration` в папке `config`. Сервис получает готовый **bean** и только использует его.

## Способы

### 1. Карта "ключ → реализация" — пакет `registry`

`NotificationSenderConfiguration` получает от контейнера все реализации `NotificationSender` (Email, Telegram, Viber) и собирает **bean** `Map<NotificationChannel, NotificationSender>`. Ключ каждой реализации — значение её метода `channel()`. `NotificationService` берёт реализацию из карты по каналу из запроса.

### 2. Список в порядке попыток — пакет `fallback`

`PaymentGatewayConfiguration` создаёт шлюзы и возвращает **bean** `List<PaymentGateway>`. Порядок элементов списка — порядок попыток. `PaymentService` пробует шлюзы по очереди, пока один не проведёт платёж.

### 3. Реализация сама отвечает, подходит ли она — пакет `supports`

`ShippingCalculatorConfiguration` возвращает **bean** `List<ShippingCalculator>` в порядке проверки. `ShippingService` берёт первый калькулятор, у которого `supports(parcel)` вернул `true`.

### 4. Списки, которые различаются параметром типа — пакет `generics`

`OrderEventConfiguration` регистрирует два **bean**: `List<DomainEventHandler<OrderCreated>>` и `List<DomainEventHandler<OrderCancelled>>`. Spring внедряет в `OrderService` каждый список по параметру типа, поэтому `@Qualifier` не нужен.

### 5. Одна реализация по настройке — пакет `conditional`

`DocumentStorageConfiguration` содержит два `@Bean`-метода с `@ConditionalOnProperty`. При старте Spring Boot вызывает только тот метод, чьё условие совпало с `examples.storage.type`. `DocumentService` получает единственный `DocumentStorage`.

## Чем способы отличаются

| Способ | Что собирает конфигурация | Как сервис выбирает реализацию |
|---|---|---|
| `registry` | `Map<NotificationChannel, NotificationSender>` | по ключу из запроса |
| `fallback` | `List<PaymentGateway>` | первая реализация, которая сработала без ошибки |
| `supports` | `List<ShippingCalculator>` | первая реализация с `supports == true` |
| `generics` | два `List<DomainEventHandler<...>>` | вызывает все реализации своего списка |
| `conditional` | одна `DocumentStorage` | выбора нет, реализация одна |
