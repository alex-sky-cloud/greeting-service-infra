# Урок 11. **Rate limiter** на **Redis** для защиты от перебора паролей

После урока вы сможете ограничить число попыток входа в Spring Boot приложении, даже если оно запущено в нескольких экземплярах.

<a id="toc"></a>
## Оглавление

- [Зачем Redis](#lesson11-zachem)
- [Идея алгоритма](#lesson11-ideya)
- [Шаг 1. Зависимости](#lesson11-zavisimosti)
- [Шаг 2. Настройка Redis](#lesson11-nastroyka)
- [Шаг 3. Сервис RateLimiterService](#lesson11-servis)
- [Шаг 4. Контроллер](#lesson11-kontroller)
- [Что происходит при нескольких инстансах](#lesson11-instansy)
- [Выводы](#lesson11-vyvody)

<a id="lesson11-zachem"></a>
## Зачем Redis

Злоумышленник перебирает пароли к чужому аккаунту. Нужно разрешить не больше 5 попыток за 5 минут. После этого пользователь получает бан на 15 минут.

Счётчик в памяти приложения не подходит. Приложение обычно запущено в нескольких экземплярах. Экземпляр называют **instance**. У каждого **instance** был бы свой счётчик, и лимит умножился бы на число **instance**.

**Redis** это быстрое хранилище данных в памяти. Все **instance** пишут попытки в один **Redis**. Поэтому счётчик у них общий.

[↑ К оглавлению](#toc)

<a id="lesson11-ideya"></a>
## Идея алгоритма

Используем **sliding window**. Это окно в 5 минут, которое всегда заканчивается в текущий момент.

Попытки храним в **sorted set**. **Sorted set** это структура **Redis**, где каждый элемент имеет число для сортировки. Элемент называют **member**, а число называют **score**.

- Один **sorted set** на одного пользователя.
- Одна попытка это один **member** со случайным UUID.
- **Score** попытки это время в миллисекундах.

При каждой попытке сервис делает четыре действия:

1. Удаляет попытки старше 5 минут. Это команда **ZREMRANGEBYSCORE**.
2. Добавляет текущую попытку. Это команда **ZADD**.
3. Считает попытки в окне. Это команда **ZCARD**.
4. Если попыток больше 5, ставит бан. Это команда **SET** с **TTL**. **TTL** это время жизни ключа, после которого **Redis** сам его удаляет.

![sorted set пользователя alice в окне 5 минут](images/lesson11-sorted-set-window.png)

*На рисунке две старые попытки удалены из sorted set, новая попытка добавлена с текущим временем в score, а в окне осталось 4 попытки, что не больше лимита 5.*

[↑ К оглавлению](#toc)

<a id="lesson11-zavisimosti"></a>
## Шаг 1. Зависимости

Нужен один **starter**. **Starter** это зависимость Spring Boot, которая подключает библиотеку и настраивает её автоматически.

Maven:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-web</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

Gradle:

```groovy
implementation 'org.springframework.boot:spring-boot-starter-web'
implementation 'org.springframework.boot:spring-boot-starter-data-redis'
```

**Lettuce** это клиент, через который приложение общается с **Redis**. Он уже входит в `spring-boot-starter-data-redis`. Отдельно его подключать не нужно.

[↑ К оглавлению](#toc)

<a id="lesson11-nastroyka"></a>
## Шаг 2. Настройка Redis

Адрес **Redis** задаём в `application.yml`:

```yaml
spring:
  data:
    redis:
      host: localhost
      port: 6379
```

**StringRedisTemplate** это класс Spring Data Redis для работы с **Redis**, где ключи и значения это строки. Spring Boot создаёт этот **bean** сам, когда видит `spring-boot-starter-data-redis`. Свой класс конфигурации писать не нужно. Достаточно внедрить **StringRedisTemplate** через конструктор.

[↑ К оглавлению](#toc)

<a id="lesson11-servis"></a>
## Шаг 3. Сервис RateLimiterService

```java
@Service
public class RateLimiterService {

    // длина окна: считаем попытки за последние 5 минут
    private static final Duration WINDOW = Duration.ofMinutes(5);

    // сколько попыток разрешено за окно
    private static final int MAX_ATTEMPTS = 5;

    // на сколько банить после превышения лимита
    private static final Duration BAN = Duration.ofMinutes(15);

    private final StringRedisTemplate redis;

    public RateLimiterService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean checkAttempt(String userId) {
        // ключ бана и ключ sorted set с попытками этого пользователя
        String banKey = "login:ban:" + userId;
        String attemptsKey = "login:attempts:" + userId;

        // пользователь в бане: сразу отказ
        if (Boolean.TRUE.equals(redis.hasKey(banKey))) {
            return false;
        }

        long now = System.currentTimeMillis();

        ZSetOperations<String, String> attempts = redis.opsForZSet();

        // ZREMRANGEBYSCORE: удалить попытки старше окна
        attempts.removeRangeByScore(attemptsKey, 0, now - WINDOW.toMillis());

        // ZADD: записать текущую попытку, member уникальный, score это время
        attempts.add(attemptsKey, UUID.randomUUID().toString(), now);

        // ZCARD: сколько попыток в окне, включая текущую
        Long count = attempts.zCard(attemptsKey);

        // ключ попыток сам удалится, если пользователь пропадёт
        redis.expire(attemptsKey, WINDOW);

        // лимит превышен: SET с TTL ставит бан на 15 минут
        if (count != null && count > MAX_ATTEMPTS) {
            redis.opsForValue().set(banKey, "1", BAN);
            return false;
        }

        return true;
    }
}
```

Что здесь происходит простыми словами:

- **@Service** говорит Spring создать этот класс как **bean**. Тогда его можно внедрить в контроллер.
- `opsForZSet()` возвращает **ZSetOperations**. Это объект с методами для **sorted set**.
- `hasKey` проверяет бан. Забаненные попытки не записываются, поэтому бан не продлевается сам.
- `removeRangeByScore` чистит старые попытки. После него в **sorted set** только последние 5 минут.
- `add` записывает попытку. **Member** это UUID, чтобы две попытки в одну миллисекунду не слились в одну.
- `zCard` возвращает число попыток в окне.
- `expire` задаёт **TTL** ключу попыток. Без этого ключи неактивных пользователей копились бы вечно.
- `opsForValue().set(banKey, "1", BAN)` создаёт ключ бана с **TTL**. Через 15 минут **Redis** удалит его сам.

[↑ К оглавлению](#toc)

<a id="lesson11-kontroller"></a>
## Шаг 4. Контроллер

```java
public record LoginRequest(String userId, String password) {
}
```

```java
@RestController
public class LoginController {

    private final RateLimiterService rateLimiter;

    public LoginController(RateLimiterService rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/login")
    public ResponseEntity<String> login(@RequestBody LoginRequest request) {
        // сначала лимит, и только потом проверка пароля
        if (!rateLimiter.checkAttempt(request.userId())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body("Слишком много попыток. Попробуйте позже");
        }

        // здесь обычная проверка пароля
        return ResponseEntity.ok("Попытка принята");
    }
}
```

- **LoginRequest** это **DTO** с телом запроса. **DTO** это простой объект для передачи данных.
- Контроллер вызывает `checkAttempt` до проверки пароля.
- При отказе он возвращает статус **429 Too Many Requests**. Это стандартный HTTP статус для превышения лимита.

По логике кода шесть запросов подряд для одного `userId` дадут такие ответы:

```
1-5: 200 Попытка принята
6:   429 Слишком много попыток. Попробуйте позже
```

![Шестая попытка включает бан на 15 минут](images/lesson11-ban-ttl.png)

*На рисунке шестая попытка создаёт ключ login:ban:alice с TTL 15 минут, все попытки в это время получают ответ 429, а потом Redis сам удаляет ключ.*

[↑ К оглавлению](#toc)

<a id="lesson11-instansy"></a>
## Что происходит при нескольких инстансах

Пусть приложение запущено в трёх **instance**. **Load balancer** раскидывает попытки злоумышленника по разным **instance**. **Load balancer** это компонент, который распределяет запросы между **instance**.

- Каждый **instance** пишет попытки в ключ `login:attempts:alice` одного и того же **Redis**.
- Поэтому все попытки лежат в одном **sorted set** и считаются вместе.
- Ключ бана тоже один. Его видят все **instance**.
- Шестая попытка получает отказ на любом **instance**.

![Три instance пишут в один общий Redis](images/lesson11-instances-one-redis.png)

*На рисунке три instance принимают по две попытки alice и пишут их в один sorted set login:attempts:alice, поэтому шестая попытка получает отказ.*

[↑ К оглавлению](#toc)

<a id="lesson11-vyvody"></a>
## Выводы

- Счётчик в памяти не работает, когда **instance** несколько.
- Один **Redis** даёт общий счётчик для всех **instance**.
- **Sorted set** со временем в **score** реализует **sliding window**.
- **SET** с **TTL** даёт бан, который снимается сам.
- Spring Boot сам создаёт **StringRedisTemplate**. Остаётся написать сервис и вызвать его из контроллера.

[↑ К оглавлению](#toc)
