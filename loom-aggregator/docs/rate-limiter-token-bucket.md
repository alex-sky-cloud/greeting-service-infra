# Rate limiter на алгоритме **token bucket**

После этого материала вы сможете ограничить число запросов в секунду к внешнему сервису и понять, чем **rate limiter** отличается от `Semaphore`.

<a id="toc"></a>
## Оглавление

- [Теория](#teoriya)
  - [Что такое token bucket](#chto-takoe-token-bucket)
  - [Аналогия с ведром](#analogiya-s-vedrom)
  - [Зачем нужен rate limiter](#zachem-nuzhen-rate-limiter)
  - [Отличие от Semaphore](#otlichie-ot-semaphore)
- [Код TokenBucketLimiter](#kod-tokenbucketlimiter)
- [Пример использования](#primer-ispolzovaniya)
- [Выводы](#vyvody)

<a id="teoriya"></a>
## Теория

<a id="chto-takoe-token-bucket"></a>
### Что такое **token bucket**

**Token bucket** это алгоритм, который ограничивает число запросов за единицу времени.

- Каждый запрос должен получить один **token**.
- **Tokens** появляются с постоянной скоростью, например 10 штук в секунду.
- Если свободного **token** нет, запрос отклоняется.

<a id="analogiya-s-vedrom"></a>
### Аналогия с ведром

Представьте ведро, в которое капают жетоны.

- Ведро вмещает ограниченное число жетонов. Это ёмкость ведра, или **burst**.
- Жетоны капают в ведро с постоянной скоростью. Если ведро полное, лишние жетоны пропадают.
- Каждый запрос забирает из ведра один жетон.
- Если ведро пустое, запрос уходит без жетона и получает отказ.

Полное ведро позволяет пропустить короткий всплеск запросов. После всплеска запросы проходят не быстрее, чем капают жетоны.

<a id="zachem-nuzhen-rate-limiter"></a>
### Зачем нужен **rate limiter**

Внешний сервис часто разрешает только ограниченное число запросов в секунду. Банк, биржа или чужое API могут вернуть ошибку `429 Too Many Requests` или заблокировать клиента.

**virtual threads** позволяют запустить тысячи запросов сразу. Поэтому скорость отправки запросов нужно ограничивать отдельно. Для этого и нужен **rate limiter**.

<a id="otlichie-ot-semaphore"></a>
### Отличие от `Semaphore`

`Semaphore` и **rate limiter** ограничивают разные величины.

- `Semaphore` ограничивает число запросов, которые выполняются **одновременно**. **Permit** возвращается методом `release()`, когда запрос закончился.
- **Rate limiter** ограничивает число запросов **за единицу времени**. **Token** не возвращается. Новые **tokens** появляются сами с течением времени.

Пример. `Semaphore(10)` при запросах по 100 мс пропустит около 100 запросов в секунду. **Rate limiter** на 10 запросов в секунду пропустит 10 запросов в секунду, какой бы короткой ни была работа.

[↑ К оглавлению](#toc)

<a id="kod-tokenbucketlimiter"></a>
## Код `TokenBucketLimiter`

Класс хранит всё состояние в одном `AtomicLong`. Поэтому ему не нужны блокировки, а потоки договариваются через `compareAndSet`.

```java
/**
 * TokenBucketLimiter это класс-контейнер для состояния rate limiter.
 * Он ограничивает число запросов в секунду по алгоритму token bucket.
 * Класс потокобезопасен и работает без блокировок, только через AtomicLong.
 */
static final class TokenBucketLimiter {

    // Интервал между появлением двух соседних token в наносекундах.
    // При лимите 10 запросов в секунду новый token появляется каждые 100 мс.
    private final long refillIntervalNanos;

    // Ёмкость ведра, выраженная во времени.
    // Это время, за которое пустое ведро наполняется до конца.
    // Она ограничивает, сколько token может накопиться для всплеска запросов.
    private final long burstNanos;

    // Момент времени по System.nanoTime(), когда освободится следующий token.
    // Это поле заменяет счётчик token: чем дальше этот момент в прошлом, тем больше token в ведре.
    // Если этот момент ещё не наступил, свободного token нет.
    private final AtomicLong nextFreeTokenNanos;

    /**
     * Создаёт ведро на permitsPerSecond token.
     * Ведро это ограниченный запас token, которые копятся, пока запросов нет.
     * В ведро с постоянной скоростью складываются token, по одному каждые refillIntervalNanos.
     */
    TokenBucketLimiter(int permitsPerSecond) {
        // Делим одну секунду на число token, чтобы получить интервал между ними.
        this.refillIntervalNanos = TimeUnit.SECONDS.toNanos(1) / permitsPerSecond;

        // Ведро вмещает permitsPerSecond token, то есть наполняется за одну секунду.
        this.burstNanos = refillIntervalNanos * permitsPerSecond;

        // В начале ведро полное.
        // Мы сдвигаем момент следующего token на burstNanos в прошлое.
        // Тогда для limiter все token уже накопились, и первые permitsPerSecond запросов пройдут сразу.
        this.nextFreeTokenNanos = new AtomicLong(System.nanoTime() - burstNanos);
    }

    /**
     * Пытается взять один token без ожидания.
     * Возвращает true, если token получен, и false, если ведро пустое.
     */
    boolean tryAcquire() {
        // Цикл while (true) нужен, потому что несколько потоков могут одновременно менять nextFreeTokenNanos.
        // Если другой поток успел изменить значение раньше нас, compareAndSet вернёт false, и мы повторим попытку.
        // Цикл заканчивается только через return: true, когда token получен, или false, когда token нет.
        while (true) {
            long now = System.nanoTime();
            long next = nextFreeTokenNanos.get();

            // Если ведро долго не трогали, token не копятся сверх ёмкости ведра.
            long base = Math.max(next, now - burstNanos);

            // Следующий token появится только в будущем, значит, свободного token нет.
            if (base + refillIntervalNanos > now) {
                return false;
            }

            // Забираем один token: сдвигаем момент следующего token на один интервал вперёд.
            // compareAndSet запишет новое значение, только если никто не изменил поле после нашего чтения.
            if (nextFreeTokenNanos.compareAndSet(next, base + refillIntervalNanos)) {
                return true;
            }
        }
    }
}
```

[↑ К оглавлению](#toc)

<a id="primer-ispolzovaniya"></a>
## Пример использования

Пример запускает 100 **virtual threads**. Все они почти одновременно обращаются к **rate limiter** с лимитом 10 запросов в секунду.

```java
public static void main(String[] args) {
    // Rate limiter пропускает не больше 10 запросов в секунду.
    TokenBucketLimiter limiter = new TokenBucketLimiter(10);

    // Счётчик permits хранит число запросов, которые получили token и были пропущены.
    AtomicLong permits = new AtomicLong();

    // Счётчик rejected считает запросы, которые не получили token и были отклонены.
    AtomicLong rejected = new AtomicLong();

    // Блок try-with-resources создаёт executor, который запускает каждую задачу в новом virtual thread.
    // При выходе из блока метод close() ждёт, пока все задачи завершатся.
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

        // Запускаем 100 запросов, каждый в своём virtual thread.
        for (int index = 0; index < 100; index++) {
            executor.submit(() -> {
                // Конструкция if-else позволяет rate limiter решить судьбу запроса.
                // Если token есть, запрос пропускается к внешнему сервису.
                // Если token нет, запрос сразу отклоняется и не нагружает сервис.
                if (limiter.tryAcquire()) {
                    permits.incrementAndGet();
                } else {
                    rejected.incrementAndGet();
                }
            });
        }
    }

    System.out.println("прошло: " + permits.get() + ", отклонено: " + rejected.get());
}
```

Вывод:

```text
прошло: 10, отклонено: 90
```

Ведро в начале полное, поэтому первые 10 запросов получили **token**. Остальные 90 запросов пришли за доли секунды, новых **tokens** за это время не появилось, и они были отклонены.

[↑ К оглавлению](#toc)

<a id="vyvody"></a>
## Выводы

- **Rate limiter** ограничивает число запросов за единицу времени, а `Semaphore` ограничивает число одновременных запросов.
- **Token bucket** копит **tokens** в ведре ограниченной ёмкости и пропускает короткий всплеск запросов.
- Всё состояние limiter помещается в одно поле `AtomicLong`. В нём хранится момент, когда освободится следующий **token**.
- Цикл `while (true)` с `compareAndSet` делает limiter потокобезопасным без блокировок.
- Метод `tryAcquire()` не ждёт. Он сразу возвращает `true` или `false`, и вызывающий код решает, пропустить запрос или отклонить.

[↑ К оглавлению](#toc)
