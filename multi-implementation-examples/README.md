# multi-implementation-examples

## О чём проект

Проект показывает пять способов работы с несколькими реализациями одного интерфейса в Spring. Все примеры устроены одинаково.

1. Класс с `@Configuration` в папке `config` собирает реализации: в карту, в список или выбирает одну по условию.
2. Spring регистрирует результат сборки как **bean**.
3. Сервис получает этот **bean** через конструктор и только использует его.
4. Контроллер передаёт запрос в сервис и ничего не знает о реализациях.

Краткая карта способов лежит в `PROJECT-MAP.md`.

## Запуск

Для проекта нужен JDK 21. База данных не используется.

```bash

cd /mnt/d/Project_infra/greeting-service-infra/multi-implementation-examples
./gradlew test
./gradlew bootRun
```

Приложение слушает порт `8090`.

## Примеры

### registry — карта "ключ → реализация"

`NotificationSenderConfiguration` получает от Spring все `@Component`-реализации как `List<NotificationSender>` и кладёт их в `EnumMap` по ключу `channel()`: `EMAIL`, `TELEGRAM`, `VIBER`. `NotificationService` получает **bean** `Map<NotificationChannel, NotificationSender>` и берёт реализацию по каналу из запроса.

```bash

curl -X POST localhost:8090/api/notifications -H 'Content-Type: application/json' -d '{"channel":"TELEGRAM","recipient":"@anna","text":"hi"}'
```

### fallback — список в порядке попыток

`PaymentGatewayConfiguration` создаёт три шлюза и возвращает их как **bean** `List<PaymentGateway>`. Порядок элементов списка — порядок попыток. `PaymentService` пробует шлюзы по очереди и переходит к следующему шлюзу, если текущий недоступен.

```bash

curl -X POST localhost:8090/api/payments -H 'Content-Type: application/json' -d '{"orderId":"order-42","amount":1500}'
```

### supports — реализация сама отвечает, подходит ли она

`ShippingCalculatorConfiguration` возвращает **bean** `List<ShippingCalculator>` в порядке проверки: грузовой, по России, за границу. `ShippingService` берёт первый калькулятор, у которого `supports(parcel)` вернул `true`.

```bash

curl -X POST localhost:8090/api/shipping/quotes -H 'Content-Type: application/json' -d '{"weightKg":2,"destinationCountry":"RU"}'
```

### generics — списки, которые различаются параметром типа

`OrderEventConfiguration` регистрирует два **bean**: `List<DomainEventHandler<OrderCreated>>` и `List<DomainEventHandler<OrderCancelled>>`. Конструктор `OrderService` объявляет оба типа, и Spring внедряет каждый список по параметру типа.

```bash

curl -X POST localhost:8090/api/orders -H 'Content-Type: application/json' -d '{"customerEmail":"anna@example.com","productCode":"BOOK-1","quantity":2}'
```

### conditional — одна реализация по настройке

`DocumentStorageConfiguration` содержит два `@Bean`-метода с `@ConditionalOnProperty`. При старте Spring Boot вызывает только тот метод, чьё условие совпало с `examples.storage.type`. `DocumentService` получает единственный `DocumentStorage`.

```bash

./gradlew bootRun --args='--examples.storage.type=filesystem'
curl localhost:8090/api/documents/storage
```

## Основание в документации

### Внедрение bean-карты и bean-списка

**Утверждение:** Spring внедряет **bean**, который сам является `Map` или `List`, если тип элементов виден в сигнатуре `@Bean`-метода. На этом построены примеры `registry`, `fallback`, `supports` и `generics`.

**Источник:** https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired-qualifiers.html

**Цитата:**

> …you can match collection, `Map`, and array types through Spring's `@Autowired` type matching algorithm as well, as long as the element type information is preserved in `@Bean` return type signatures or collection inheritance hierarchies.

**Перевод:**

> …коллекции, `Map` и массивы тоже можно сопоставить алгоритмом сопоставления типов `@Autowired`, если информация о типе элементов сохранена в сигнатуре возвращаемого типа `@Bean`-метода или в иерархии наследования коллекции.

### Generic-тип как квалификатор

**Утверждение:** Spring различает **bean** по параметру generic-типа без `@Qualifier`. На этом построен пример `generics`.

**Источник:** https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/generics-as-qualifiers.html

**Цитата:**

> In addition to the `@Qualifier` annotation, you can use Java generic types as an implicit form of qualification.

**Перевод:**

> Помимо аннотации `@Qualifier`, можно использовать generic-типы Java как неявную форму квалификации.

### Условная регистрация bean

**Утверждение:** `@ConditionalOnProperty` включает конфигурацию по значению настройки. На этом построен пример `conditional`.

**Источник:** https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html

**Цитата:**

> The `@ConditionalOnProperty` annotation lets configuration be included based on a Spring Environment property. … With both annotations you can also create more advanced checks by using the `havingValue` and `matchIfMissing` attributes.

**Перевод:**

> Аннотация `@ConditionalOnProperty` позволяет включать конфигурацию в зависимости от свойства Spring Environment. … С помощью атрибутов `havingValue` и `matchIfMissing` можно задать более точные проверки.
