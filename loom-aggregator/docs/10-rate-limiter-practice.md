# Урок 10. Практика: **rate limiter** на алгоритме **token bucket**

После урока вы сможете сами написать **rate limiter**, который пропускает не больше заданного числа запросов в секунду.

<a id="toc"></a>
## Оглавление

- [Краткая теория](#lesson10-teoriya)
- [Сравнение алгоритмов rate limiting](#lesson10-sravnenie)
- [Постановка задачи](#lesson10-zadacha)
  - [Поля класса](#lesson10-polya)
  - [Требования к методам](#lesson10-metody)
  - [Заготовка класса](#lesson10-zagotovka)
- [Пример использования](#lesson10-primer)
- [Проверка](#lesson10-proverka)
- [Решение для самопроверки](#lesson10-reshenie)

<a id="lesson10-teoriya"></a>
## Краткая теория

**Token bucket** это алгоритм, который ограничивает число запросов за единицу времени. Представьте ведро с жетонами. Каждый запрос забирает из ведра один жетон, а если ведро пустое, запрос получает отказ. Жетоны сами добавляются в ведро с постоянной скоростью, но ведро не вмещает больше своей ёмкости. В отличие от `Semaphore`, который ограничивает число **одновременных** запросов и получает **permit** обратно через `release()`, **rate limiter** ограничивает число запросов **в секунду**, и жетон назад не возвращается.

![Token bucket: запрос забирает жетон из ведра, а пустое ведро даёт отказ](images/lesson10-token-bucket.png)

*На рисунке слева запрос забирает один жетон из ведра и проходит, а справа ведро пусто, поэтому запрос получает отказ.*

[↑ К оглавлению](#toc)

<a id="lesson10-sravnenie"></a>
## Сравнение алгоритмов rate limiting

**Token bucket** не единственный алгоритм для **rate limiter**. Ниже четыре распространённых алгоритма. Сначала два понятия, которые нужны для сравнения:

- **window** это интервал времени, за который считают запросы. Например, одна секунда.
- **burst** это всплеск, то есть много запросов, которые пришли почти одновременно.

- **Token bucket**
  - Когда берут: нужен средний лимит, но допустимы кратковременные **burst**. Жетоны копятся до ёмкости ведра.
  - Минус: накопленный запас позволяет сразу пропустить пачку запросов размером с ёмкость ведра.
- **Sliding window**
  - Когда берут: нужен жёсткий лимит запросов за любой скользящий интервал. Всплеска на границе **window** нет.
  - Минус: нужно хранить время запросов или счётчики соседних окон. Поэтому памяти и вычислений больше.
- **Fixed window**
  - Когда берут: нужно самое простое решение. Хватает одного счётчика на каждое **window**.
  - Минус: на стыке двух окон может пройти почти двойной лимит.
- **Leaky bucket**
  - Когда берут: нужен сглаженный равномерный выходной поток. Например, к медленному внешнему сервису.
  - Минус: **burst** не проходит сразу. Запросы ждут в очереди или отбрасываются, когда очередь полна.

![Fixed window и sliding window при лимите 10 запросов в секунду](images/lesson10-fixed-vs-sliding-window.png)

*На рисунке одни и те же 20 запросов пришли на стыке двух окон: fixed window пропустил все 20, а sliding window отклонил вторые 10, потому что в его окне уже было 10 запросов.*

![Leaky bucket выдаёт запросы из очереди ровным потоком](images/lesson10-leaky-bucket.png)

*На рисунке burst запросов ждёт в очереди внутри ведра, лишний запрос отбрасывается, а к медленному сервису запросы уходят через равные промежутки времени.*

Вывод:

- Всплески допустимы, значит берут **token bucket**.
- Нужен строгий лимит за любой интервал, значит берут **sliding window**.
- Нужна простота, значит берут **fixed window**.
- Нужен ровный поток на выходе, значит берут **leaky bucket**.

[↑ К оглавлению](#toc)

<a id="lesson10-zadacha"></a>
## Постановка задачи

Нужно реализовать класс `TokenBucketLimiter`. Этот класс и есть «ведро». Он хранит жетоны, пополняет их со временем и решает, пропустить запрос или отклонить.

<a id="lesson10-polya"></a>
### Поля класса

- `AtomicLong permits` хранит, сколько **tokens** сейчас лежит в ведре.
- `AtomicLong rejected` считает, сколько запросов было отклонено.
- `long nextFreeTokenNanos` хранит момент по `System.nanoTime()`, когда в ведро добавится следующий **token**.
- `long refillIntervalNanos` задаёт интервал пополнения. Это время между появлением двух соседних **tokens**. При лимите 10 запросов в секунду интервал равен 100 мс.
- `long burstNanos` задаёт вместимость ведра, выраженную во времени. Это время, за которое пустое ведро наполняется до конца. Вместимость в штуках равна `burstNanos / refillIntervalNanos`.

<a id="lesson10-metody"></a>
### Требования к методам

**Конструктор** `TokenBucketLimiter(int permitsPerSecond)`.

- Вычисляет `refillIntervalNanos` как одну секунду, делённую на `permitsPerSecond`.
- Вычисляет `burstNanos` так, чтобы ведро вмещало `permitsPerSecond` **tokens**.
- Делает ведро изначально полным. В `permits` сразу лежат все `permitsPerSecond` **tokens**.
- Записывает в `nextFreeTokenNanos` момент, когда появится следующий **token**.

**Метод** `boolean tryAcquire()`.

- Сначала добавляет в ведро **tokens**, которые появились с прошлого вызова. Ведро при этом не переполняется.
- Затем в цикле `while (true)` пытается забрать один **token** через `compareAndSet`.
- Если **token** забран, метод возвращает `true`.
- Если ведро пустое, метод увеличивает `rejected` и возвращает `false`.
- В комментарии объясните, зачем нужен `while (true)` и как цикл останавливается.

**Метод** `long rejected()` возвращает число отклонённых запросов.

<a id="lesson10-zagotovka"></a>
### Заготовка класса

Замените каждую строку `throw new UnsupportedOperationException("TODO")` своим кодом. Имена полей и методов менять нельзя.

```java
static final class TokenBucketLimiter {
    private final AtomicLong permits = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    private long nextFreeTokenNanos;
    private final long refillIntervalNanos;
    private final long burstNanos;

    TokenBucketLimiter(int permitsPerSecond) {
        this.refillIntervalNanos = TimeUnit.SECONDS.toNanos(1) / permitsPerSecond;
        this.burstNanos = refillIntervalNanos * permitsPerSecond;
        throw new UnsupportedOperationException("TODO");
    }

    boolean tryAcquire() {
        throw new UnsupportedOperationException("TODO");
    }

    long rejected() {
        return rejected.get();
    }
}
```

[↑ К оглавлению](#toc)

<a id="lesson10-primer"></a>
## Пример использования

Пример запускает 100 **virtual threads**. Все они почти одновременно обращаются к **rate limiter** с лимитом 10 запросов в секунду.

```java
public static void main(String[] args) {
    // Rate limiter пропускает не больше 10 запросов в секунду.
    TokenBucketLimiter limiter = new TokenBucketLimiter(10);

    // Счётчик запросов, которые получили token и были пропущены.
    AtomicLong passed = new AtomicLong();

    // Executor запускает каждую задачу в новом virtual thread, а close() ждёт завершения всех задач.
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {

        // Запускаем 100 запросов, каждый в своём virtual thread.
        for (int index = 0; index < 100; index++) {
            executor.submit(() -> {
                // Если token есть, запрос пропускается к сервису.
                // Если token нет, limiter сам увеличит счётчик rejected, и запрос отклоняется.
                if (limiter.tryAcquire()) {
                    passed.incrementAndGet();
                }
            });
        }
    }

    System.out.println("прошло: " + passed.get() + ", отклонено: " + limiter.rejected());
}
```

[↑ К оглавлению](#toc)

<a id="lesson10-proverka"></a>
## Проверка

Запустите пример со своей реализацией. При лимите 10 запросов в секунду должно получиться так.

```text
прошло: 10, отклонено: 90
```

- Ведро в начале полное, поэтому первые 10 запросов получают **token**.
- Остальные 90 запросов приходят за доли секунды. Новых **tokens** за это время не появляется, и запросы отклоняются.
- Сумма пропущенных и отклонённых запросов всегда равна 100.

![100 запросов к ведру с 10 жетонами](images/lesson10-example-100-requests.png)

*На рисунке 100 запросов пришли к полному ведру с 10 жетонами, поэтому 10 запросов прошли, а 90 были отклонены.*

Если прошло больше 10 запросов, проверьте, что ведро не переполняется при пополнении. Если прошло меньше 10, проверьте, что конструктор делает ведро полным.

[↑ К оглавлению](#toc)

<a id="lesson10-reshenie"></a>
## Решение для самопроверки

Откройте решение только после того, как напишете своё.

<details>
<summary>Показать решение</summary>

```java
/**
 * TokenBucketLimiter это ведро с tokens.
 * Он пропускает не больше permitsPerSecond запросов в секунду и отклоняет остальные.
 */
static final class TokenBucketLimiter {
    // Сколько tokens сейчас лежит в ведре.
    private final AtomicLong permits = new AtomicLong();

    // Сколько запросов было отклонено.
    private final AtomicLong rejected = new AtomicLong();

    // Момент, когда в ведро добавится следующий token.
    private long nextFreeTokenNanos;

    // Время между появлением двух соседних tokens.
    private final long refillIntervalNanos;

    // Вместимость ведра, выраженная во времени.
    private final long burstNanos;

    TokenBucketLimiter(int permitsPerSecond) {
        this.refillIntervalNanos = TimeUnit.SECONDS.toNanos(1) / permitsPerSecond;
        this.burstNanos = refillIntervalNanos * permitsPerSecond;

        // В начале ведро полное: все tokens уже на месте.
        this.permits.set(burstNanos / refillIntervalNanos);

        // Следующий token появится через один интервал.
        this.nextFreeTokenNanos = System.nanoTime() + refillIntervalNanos;
    }

    boolean tryAcquire() {
        refill();

        // Цикл while (true) нужен, потому что несколько virtual threads могут одновременно забирать tokens.
        // Если другой поток изменил permits между чтением и записью, compareAndSet вернёт false, и мы повторим попытку.
        // Цикл останавливается только через return: true, когда token забран, или false, когда ведро пустое.
        while (true) {
            long current = permits.get();

            // Ведро пустое, запрос отклоняется.
            if (current == 0) {
                rejected.incrementAndGet();
                return false;
            }

            // Забираем один token, если никто не успел изменить permits.
            if (permits.compareAndSet(current, current - 1)) {
                return true;
            }
        }
    }

    long rejected() {
        return rejected.get();
    }

    // Добавляет tokens, которые появились с прошлого пополнения, но не больше вместимости ведра.
    // Метод synchronized, потому что поле nextFreeTokenNanos обычное, а не атомарное.
    private synchronized void refill() {
        long now = System.nanoTime();
        if (now < nextFreeTokenNanos) {
            return;
        }

        // Сколько tokens появилось с момента nextFreeTokenNanos.
        long newTokens = (now - nextFreeTokenNanos) / refillIntervalNanos + 1;
        long capacity = burstNanos / refillIntervalNanos;

        permits.updateAndGet(current -> Math.min(capacity, current + newTokens));
        nextFreeTokenNanos += newTokens * refillIntervalNanos;
    }
}
```

</details>

[↑ К оглавлению](#toc)
