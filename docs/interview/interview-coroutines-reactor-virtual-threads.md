# Шпаргалка к собеседованию: Kotlin Coroutines, Project Reactor, Virtual Threads

## Оглавление

- [1. Что такое корутина](#1-что-такое-корутина)
- [2. Что такое Project Reactor](#2-что-такое-project-reactor)
- [3. Корутины vs Reactor: главное отличие](#3-корутины-vs-reactor-главное-отличие)
- [4. Корутина как state machine](#4-корутина-как-state-machine)
- [5. Virtual Threads (Java 21) vs корутины](#5-virtual-threads-java-21-vs-корутины)
- [6. Сколько потоков используется](#6-сколько-потоков-используется)
- [7. Ответ за 30 секунд](#7-ответ-за-30-секунд)

---

## 1. Что такое корутина

Корутина — это приостанавливаемое вычисление. Она позволяет писать конкурентный код в обычном последовательном стиле. Пока корутина ждёт данные, поток не блокируется и может выполнять другую корутину.

- Источник: https://kotlinlang.org/docs/coroutines-basics.html

EN:

> A coroutine is a suspendable computation that lets you write concurrent code in a clear, sequential style.

RU:

> Корутина — это приостанавливаемое вычисление, которое позволяет писать конкурентный код в понятном последовательном стиле.

Корутина не привязана к конкретному потоку: может приостановиться на одном и продолжить на другом, поэтому много корутин делят один пул потоков.

- Источник: https://kotlinlang.org/docs/coroutines-basics.html

EN:

> A coroutine isn't bound to a specific thread. It can suspend on one thread and resume on another, so many coroutines can share the same thread pool.

RU:

> Корутина не привязана к конкретному потоку. Она может приостановиться на одном потоке и продолжить на другом, поэтому многие корутины могут использовать один и тот же пул потоков.

Корутины образуют иерархию (structured concurrency): отмена или ошибка родителя рекурсивно отменяет детей.

- Источник: https://kotlinlang.org/docs/coroutines-basics.html

EN:

> If the parent coroutine fails or gets canceled, all its child coroutines are recursively canceled too.

RU:

> Если родительская корутина завершается ошибкой или отменяется, все её дочерние корутины тоже рекурсивно отменяются.

## 2. Что такое Project Reactor

Reactor — неблокирующая реактивная библиотека для JVM с управлением backpressure. Данные представлены как `Flux` (0..N элементов) и `Mono` (0..1 элемент), а логика строится цепочкой операторов.

- Источник: https://projectreactor.io/docs/core/3.6.8/reference/index.html

EN:

> Reactor is a fully non-blocking reactive programming foundation for the JVM, with efficient demand management (in the form of managing "backpressure").

RU:

> Reactor — это полностью неблокирующая основа реактивного программирования для JVM с эффективным управлением спросом (в форме управления «backpressure»).

Backpressure работает через запрос (`request`) от потребителя к источнику.

- Источник: https://projectreactor.io/docs/core/release/reference/coreFeatures/simple-ways-to-create-a-flux-or-mono-and-subscribe-to-it.html

EN:

> When implementing backpressure in Reactor, the way consumer pressure is propagated back to the source is by sending a `request` to the upstream operator.

RU:

> При реализации backpressure в Reactor давление потребителя передаётся обратно источнику путём отправки `request` вышестоящему оператору.

## 3. Корутины vs Reactor: главное отличие

Корутины — это способ писать неблокирующий код императивно (`suspend`, `launch`, `async`). Reactor — это декларативная модель потоков данных (`Mono`/`Flux` + операторы + backpressure). Для одного значения корутина обычно проще: `suspend fun getUser(): User`, а в Reactor это `Mono<User>`.

Они не взаимоисключающие: есть интеграция `awaitSingle()` (Mono в suspend) и `mono { ... }` (корутина в Mono).

- Источник: https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-reactor/kotlinx.coroutines.reactor/

EN:

> suspend fun <T> Mono<T>.awaitSingle(): T — Awaits the single value from the given Mono without blocking the thread and returns the resulting value.

RU:

> suspend fun <T> Mono<T>.awaitSingle(): T — ожидает единственное значение из данного Mono без блокировки потока и возвращает результат.

## 4. Корутина как state machine

Да, корутину можно описать как state machine. Компилятор превращает suspend-функцию в конечный автомат: каждое состояние соответствует точке приостановки. В декомпилированном коде видно класс, реализующий `Continuation`, поле-метку состояния (`label`) и поля для локальных переменных.

- Источник: https://github.com/Kotlin/KEEP/blob/master/proposals/coroutines.md

EN:

> Main idea: a suspending function is compiled to a state machine, where states correspond to suspension points.

RU:

> Основная идея: suspend-функция компилируется в конечный автомат, где состояния соответствуют точкам приостановки.

Спецификация языка подтверждает связь suspend-функции с генерируемым подтипом `Continuation`.

- Источник: https://kotlinlang.org/spec/pdf/sections/asynchronous-programming-with-coroutines.pdf

EN:

> Every suspending function is associated with a generated Continuation subtype

RU:

> Каждая suspend-функция связана со сгенерированным подтипом Continuation.

Важно: state machine — это реализация, а не модель для разработчика. Для программиста это обычный последовательный код.

## 5. Virtual Threads (Java 21) vs корутины

Виртуальный поток — это настоящий `java.lang.Thread`, не привязанный к потоку ОС. Можно писать обычный блокирующий код, а JVM сама снимает виртуальный поток с carrier-потока при блокировке на I/O.

- Источник: https://openjdk.org/jeps/444

EN:

> A virtual thread is an instance of `java.lang.Thread` that is not tied to a particular OS thread.

RU:

> Виртуальный поток — это экземпляр `java.lang.Thread`, не привязанный к конкретному потоку ОС.

Блокирующие вызовы приводят к автоматической приостановке виртуального потока.

- Источник: https://openjdk.org/jeps/444

EN:

> When code running in a virtual thread calls a blocking I/O operation in the `java.*` API, the runtime performs a non-blocking OS call and automatically suspends the virtual thread until it can be resumed later.

RU:

> Когда код в виртуальном потоке вызывает блокирующую операцию ввода-вывода из `java.*` API, среда выполнения делает неблокирующий вызов ОС и автоматически приостанавливает виртуальный поток до возможности продолжения.

Ключевые отличия:

- Virtual thread — stackful: стек виртуального потока хранится в куче как stack chunk-объекты. Корутина — stackless: компилятор сохраняет состояние в `Continuation`.
- Virtual thread не требует явных точек приостановки (не cooperative). В корутинах приостановка возможна только в `suspend`-вызовах.
- Virtual thread — замена thread-per-request. Корутины дают ещё structured concurrency, dispatchers, `Flow`.

- Источник: https://openjdk.org/jeps/444

EN:

> The stacks of virtual threads are stored in Java's garbage-collected heap as *stack chunk* objects.

RU:

> Стеки виртуальных потоков хранятся в управляемой сборщиком мусора куче Java в виде объектов *stack chunk*.

EN:

> Virtual threads do not require or expect application code to explicitly hand control back to the scheduler; in other words, virtual threads are not *cooperative*.

RU:

> Виртуальные потоки не требуют и не ожидают, что код приложения будет явно возвращать управление планировщику; иными словами, виртуальные потоки не являются *кооперативными*.

Виртуальные потоки не быстрее обычных — они дают масштаб (throughput), а не скорость.

- Источник: https://openjdk.org/jeps/444

EN:

> Virtual threads are not faster threads — they do not run code any faster than platform threads. They exist to provide scale (higher throughput), not speed (lower latency).

RU:

> Виртуальные потоки — это не более быстрые потоки: они не выполняют код быстрее платформенных. Они существуют для масштаба (больший throughput), а не для скорости (меньшая задержка).

## 6. Сколько потоков используется

Число потоков — не фиксированное «3–4», а зависит от настроек.

Для виртуальных потоков: планировщик — `ForkJoinPool`, параллелизм по умолчанию равен числу доступных процессоров, настраивается через `jdk.virtualThreadScheduler.parallelism`.

- Источник: https://openjdk.org/jeps/444

EN:

> The *parallelism* of the scheduler is the number of platform threads available for the purpose of scheduling virtual threads. By default it is equal to the number of available processors, but it can be tuned with the system property `jdk.virtualThreadScheduler.parallelism`.

RU:

> *Параллелизм* планировщика — это число платформенных потоков, доступных для планирования виртуальных потоков. По умолчанию оно равно числу доступных процессоров, но его можно настроить системным свойством `jdk.virtualThreadScheduler.parallelism`.

Для корутин: `Dispatchers.Default` использует столько потоков, сколько ядер CPU, минимум два.

- Источник: https://kotlinlang.org/docs/coroutines-basics.html

EN:

> By default, this pool uses up to as many threads as there are CPU cores available at runtime, with a minimum of two threads.

RU:

> По умолчанию этот пул использует до стольких потоков, сколько ядер CPU доступно во время выполнения, но не меньше двух.

Нюанс: у виртуальных потоков возможен pinning (внутри `synchronized` или native-кода), когда carrier блокируется.

- Источник: https://openjdk.org/jeps/444

EN:

> There are two scenarios in which a virtual thread cannot be unmounted during blocking operations because it is *pinned* to its carrier: 1. When it executes code inside a `synchronized` block or method, or 2. When it executes a `native` method or a foreign function.

RU:

> Есть два сценария, в которых виртуальный поток не может быть отсоединён при блокирующих операциях, потому что он *закреплён* за своим carrier: 1. при выполнении кода внутри блока или метода `synchronized`; 2. при выполнении `native`-метода или внешней функции.

## 7. Ответ за 30 секунд

- Корутина — приостанавливаемое вычисление Kotlin: последовательный код без блокировки потока; компилятор превращает его в state machine на `Continuation`.
- Project Reactor — реактивные потоки `Mono`/`Flux` с операторами и backpressure.
- Virtual threads (Java 21) — дешёвые JVM-потоки со стеком в куче; позволяют писать обычный блокирующий код с масштабом асинхронного.
- Корутины и Reactor интегрируются (`awaitSingle`, `mono {}`); virtual threads заменяют thread-per-request, но не дают ни `Flow`, ни структурную отмену как в корутинах.
