# multi-implementation-examples

## О чём проект

Проект показывает четыре способа, которыми **IoC**-контейнер Spring работает с несколькими реализациями одного интерфейса. Ни в одном примере нет `@Qualifier`.

Во всех примерах одинаковое разделение слоёв:

- **controller** принимает HTTP-запрос и передаёт данные в сервис. Контроллер не знает, сколько реализаций существует и какая из них выбрана.
- **service** содержит интерфейс, его реализации и сервис с бизнес-логикой. Сервис получает реализации от контейнера через конструктор.
- **config** содержит настройки (`@ConfigurationProperties`) и, где нужно, `@Bean`-методы.
- **domain** содержит запросы, ответы и **exception** предметной области.

## Чем примеры отличаются

| Пример | Что внедряет контейнер | Кто выбирает реализацию |
|---|---|---|
| `ordered` | `List<PaymentGateway>`, отсортированный по `@Order` | сервис перебирает список до первого успешного шлюза |
| `supports` | `List<ShippingCalculator>`, отсортированный по `@Order` | каждая реализация сама отвечает через `supports(Parcel)` |
| `generics` | два списка `List<DomainEventHandler<OrderCreated>>` и `List<DomainEventHandler<OrderCancelled>>` | контейнер раскладывает **bean** по спискам по generic-типу |
| `conditional` | один `DocumentStorage` | контейнер при старте регистрирует только одну реализацию по настройке |

В первых трёх примерах контейнер создаёт все реализации, а выбор происходит при каждом запросе. В примере `conditional` выбор происходит один раз при старте, и в контейнере остаётся ровно одна реализация.

## Запуск

Для проекта нужны JDK 21 и Maven. База данных не используется: все примеры работают в памяти или с файлами.

```bash

cd /mnt/d/Project_infra/greeting-service-infra/multi-implementation-examples
mvn test
mvn spring-boot:run
```

Приложение слушает порт `8090`.

## Пример 1. ordered — платёжные шлюзы с резервом

### Задача

Сервис оплаты должен провести платёж через основной шлюз. Если основной шлюз недоступен, сервис пробует следующий шлюз по приоритету.

### Как устроено

1. Классы `StripePaymentGateway`, `PayPalPaymentGateway` и `BankTransferPaymentGateway` реализуют интерфейс `PaymentGateway` и помечены `@Order(1)`, `@Order(2)` и `@Order(3)`.
2. Spring создаёт три **bean** и внедряет их в конструктор `PaymentService` как `List<PaymentGateway>`. Spring сортирует список по значению `@Order`.
3. Метод `PaymentService.pay` перебирает список по порядку. Если шлюз бросает `GatewayUnavailableException`, сервис записывает имя шлюза в пропущенные и берёт следующий шлюз.
4. Если ни один шлюз не провёл платёж, сервис бросает `AllGatewaysUnavailableException`, и `PaymentExceptionHandler` отвечает статусом 503.

Недоступность шлюза имитирует настройка `examples.payment.unavailable-gateways`, например `stripe`.

### Основание в документации

**Утверждение:** Spring сортирует внедряемый список по `Ordered`, `@Order` или `@Priority`. Без них порядок совпадает с порядком регистрации **bean**.

**Источник:** https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/autowired.html

**Цитата:**

> Your target beans can implement the `org.springframework.core.Ordered` interface or use the `@Order` or standard `@Priority` annotation if you want items in the array or list to be sorted in a specific order. Otherwise, their order follows the registration order of the corresponding target bean definitions in the container.

**Перевод:**

> Целевые bean могут реализовать интерфейс `org.springframework.core.Ordered` или использовать аннотацию `@Order` либо стандартную `@Priority`, если элементы массива или списка нужно отсортировать в определённом порядке. Иначе их порядок соответствует порядку регистрации определений этих bean в контейнере.

### Проверка

```bash

curl -X POST localhost:8090/api/payments -H 'Content-Type: application/json' -d '{"orderId":"order-42","amount":1500}'
curl localhost:8090/api/payments/gateways
```

## Пример 2. supports — калькуляторы доставки

### Задача

Сервис доставки должен рассчитать цену посылки. Правило расчёта зависит от веса и страны назначения.

### Как устроено

1. Интерфейс `ShippingCalculator` объявляет метод `supports(Parcel)`. Этот метод отвечает, берётся ли реализация за посылку.
2. Классы `FreightShippingCalculator` (`@Order(1)`, вес больше 30 кг), `DomesticShippingCalculator` (`@Order(2)`, страна `RU`) и `InternationalShippingCalculator` (`@Order(3)`, другая страна) реализуют этот интерфейс.
3. Spring внедряет все калькуляторы в `ShippingService` как `List<ShippingCalculator>`, отсортированный по `@Order`.
4. Метод `ShippingService.quote` берёт первый калькулятор, у которого `supports` вернул `true`. Сервис не содержит `if` по стране или весу: правило выбора живёт в каждой реализации.

Новое правило доставки добавляется новым классом с `@Component`. Сервис и контроллер при этом не меняются.

### Основание в документации

**Утверждение:** этот же приём Spring MVC использует для `HttpMessageConverter`. Каждый конвертер сам отвечает, может ли он прочитать или записать данный класс.

**Источник:** https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/http/converter/HttpMessageConverter.html

**Цитата:**

> Indicates whether the given class can be read by this converter.
>
> Indicates whether the given class can be written by this converter.

**Перевод:**

> Показывает, может ли этот конвертер прочитать данный класс.
>
> Показывает, может ли этот конвертер записать данный класс.

### Проверка

```bash

curl -X POST localhost:8090/api/shipping/quotes -H 'Content-Type: application/json' -d '{"weightKg":2,"destinationCountry":"RU"}'
curl -X POST localhost:8090/api/shipping/quotes -H 'Content-Type: application/json' -d '{"weightKg":2,"destinationCountry":"DE"}'
curl -X POST localhost:8090/api/shipping/quotes -H 'Content-Type: application/json' -d '{"weightKg":40,"destinationCountry":"RU"}'
```

Ожидаемые ответы: `domestic` 100, `international` 800, `freight` 4800.

## Пример 3. generics — обработчики событий заказа

### Задача

После создания заказа нужно зарезервировать товар и отправить письмо. После отмены заказа нужно вернуть товар на склад.

### Как устроено

1. Интерфейс `DomainEventHandler<E extends DomainEvent>` объявляет метод `handle(E)`.
2. Классы `StockReservationHandler` и `ConfirmationEmailHandler` реализуют `DomainEventHandler<OrderCreated>` и помечены `@Component`.
3. Класс `StockReleaseHandler` реализует `DomainEventHandler<OrderCancelled>`. Его регистрирует `@Bean`-метод в `OrderEventConfiguration`. Этот метод объявляет тип возврата `DomainEventHandler<OrderCancelled>`, поэтому контейнер знает generic-тип **bean**.
4. Конструктор `OrderService` принимает два параметра: `List<DomainEventHandler<OrderCreated>>` и `List<DomainEventHandler<OrderCancelled>>`. Spring кладёт в каждый список только **bean** с подходящим generic-типом.
5. Метод `OrderService.createOrder` передаёт событие `OrderCreated` первому списку. Метод `OrderService.cancelOrder` передаёт событие `OrderCancelled` второму списку.

Generic-тип здесь работает как `@Qualifier`, но его не нужно писать отдельно: он уже есть в сигнатуре класса.

### Основание в документации

**Утверждение:** Spring использует generic-тип как неявный квалификатор, в том числе при внедрении списков.

**Источник:** https://docs.spring.io/spring-framework/reference/core/beans/annotation-config/generics-as-qualifiers.html

**Цитата:**

> In addition to the `@Qualifier` annotation, you can use Java generic types as an implicit form of qualification.
>
> Generic qualifiers also apply when autowiring lists, `Map` instances and arrays.

**Перевод:**

> Помимо аннотации `@Qualifier`, можно использовать generic-типы Java как неявную форму квалификации.
>
> Generic-квалификаторы действуют и при внедрении списков, экземпляров `Map` и массивов.

### Проверка

```bash

curl -X POST localhost:8090/api/orders -H 'Content-Type: application/json' -d '{"customerEmail":"anna@example.com","productCode":"BOOK-1","quantity":2}'
curl -X POST 'localhost:8090/api/orders/order-7/cancellation?reason=out%20of%20stock'
```

## Пример 4. conditional — хранилище документов

### Задача

Сервис документов должен сохранять файлы в память при разработке и на диск в рабочем окружении. Код сервиса при этом не должен меняться.

### Как устроено

1. Классы `InMemoryDocumentStorage` и `FileSystemDocumentStorage` реализуют интерфейс `DocumentStorage`.
2. Оба класса помечены `@ConditionalOnProperty` с настройкой `examples.storage.type`. Класс `InMemoryDocumentStorage` срабатывает при значении `memory` или при отсутствии настройки. Класс `FileSystemDocumentStorage` срабатывает при значении `filesystem`.
3. При старте Spring Boot проверяет условие и регистрирует только одну реализацию. Второй **bean** в контейнере не появляется.
4. Конструктор `DocumentService` принимает один `DocumentStorage`. Неоднозначности нет, потому что кандидат один.

### Основание в документации

**Утверждение:** `@ConditionalOnProperty` включает конфигурацию по значению настройки из Environment. Атрибуты `havingValue` и `matchIfMissing` уточняют условие.

**Источник:** https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html

**Цитата:**

> The `@ConditionalOnProperty` annotation lets configuration be included based on a Spring Environment property. Use the `prefix` and `name` attributes to specify the property that should be checked. By default, any property that exists and is not equal to `false` is matched. … With both annotations you can also create more advanced checks by using the `havingValue` and `matchIfMissing` attributes.

**Перевод:**

> Аннотация `@ConditionalOnProperty` позволяет включать конфигурацию в зависимости от свойства Spring Environment. Атрибуты `prefix` и `name` задают проверяемое свойство. По умолчанию условие выполняется для любого существующего свойства, значение которого не равно `false`. … С помощью атрибутов `havingValue` и `matchIfMissing` можно задать более точные проверки.

### Проверка

```bash

mvn spring-boot:run -Dspring-boot.run.arguments=--examples.storage.type=filesystem
curl localhost:8090/api/documents/storage
```

Ответ `filesystem` показывает, что контейнер выбрал файловое хранилище.

## Тесты

Тесты лежат в `src/test/java` и проверяют каждый пример через `MockMvc`:

1. `PaymentControllerTest`, `PaymentFallbackTest`, `PaymentAllUnavailableTest` проверяют порядок шлюзов, переход к резервному шлюзу и ответ 503.
2. `ShippingControllerTest` проверяет выбор калькулятора для трёх посылок.
3. `OrderControllerTest` проверяет, что каждое событие попадает только к своим обработчикам.
4. `InMemoryStorageTest` и `FileSystemStorageTest` проверяют, что в контейнере ровно один **bean** `DocumentStorage` нужного класса.
