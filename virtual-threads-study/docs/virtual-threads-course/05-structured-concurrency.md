# Тема 05. Структурная конкурентность

> **Статус:** теория · **Дальше:** интервью в чате, затем [практика](05-structured-concurrency-tasks.md)

Команды `java`, `jfr` и `jcmd` в этой теме запускайте JDK 27. Голый `java` в терминале — это JDK 17 из `C:\jdk-17\bin`. Пишите полный путь: `"C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java"`. `StructuredTaskScope` в JDK 27 — preview API, поэтому к `java` добавляйте `--enable-preview`.

Тема объясняет, как разбить задачу на параллельные подзадачи так, чтобы ни одна подзадача не пережила задачу. `ExecutorService` запускает задачи независимо друг от друга, поэтому при сбое одной задачи остальные работают дальше. `StructuredTaskScope` связывает подзадачи с блоком кода: сбой одной подзадачи отменяет остальные, а после выхода из блока ни один поток подзадачи не работает. В JDK 27 `StructuredTaskScope` — preview API.

---

## Оглавление

- [1. Задача и её подзадачи](#1-задача-и-её-подзадачи)
- [2. open, fork, join, close](#2-open-fork-join-close)
- [3. Политика завершения: Joiner](#3-политика-завершения-joiner)
- [4. Таймаут](#4-таймаут)
- [5. Правила и наблюдаемость](#5-правила-и-наблюдаемость)
- [Вопросы для интервью](#вопросы-для-интервью)

---

## 1. Задача и её подзадачи

**Аналогия:**

Бригадир делит заказ на части и раздаёт их рабочим. Заказ сдан, только когда все части вернулись к бригадиру. Если одна часть сорвалась, бригадир сразу останавливает остальных, потому что доделывать их бессмысленно.

**Как это устроено в коде:**

- **Бригадир** — поток-владелец (**owner**). Он открывает область, запускает подзадачи и ждёт их результаты.
- **Части заказа** — подзадачи. Каждая подзадача выполняется на своём виртуальном потоке.
- **Все возвращаются к бригадиру** — время жизни подзадач ограничено блоком кода. После выхода из блока ни одна подзадача не работает.
- **Остановить остальных** — отмена. Область прерывает незавершённые подзадачи через `interrupt()`.
- **Без бригадира** — `ExecutorService` и `Future`. Если одна задача упала, другие задачи продолжают работать. Если упал сам поток, который отправил задачи, задачи тоже продолжают работать. В дампе потоков связь «задача и её подзадачи» не видна.

Сценарий оформления заказа: резерв на складе длится 400 мс, а оплата через 100 мс падает с **exception** `PaymentDeclinedException`. Запуск на JDK 27.0.1.1 дал такой результат:

| Как запущены подзадачи | Когда вызывающий поток получил **exception** | Что стало с резервом |
|---|---|---|
| `ExecutorService`, два `Future` | через 412 мс, из `get()` | доработал до конца |
| `StructuredTaskScope` | через 106 мс, из `join()` | прерван через `interrupt()` |

![ExecutorService ждёт резерв, а StructuredTaskScope отменяет его](images/05-executor-vs-scope.png)

**Что показывает рисунок:**

1. В нижнем блоке `ExecutorService` запускает резерв и оплату в момент 0 мс. Через 100 мс оплата падает.
2. Никто не отменяет резерв, поэтому резерв работает дальше. Вызывающий поток сначала ждёт резерв в `get()`, а затем `get()` оплаты бросает `ExecutionException` в момент 412 мс.
3. В верхнем блоке `StructuredTaskScope` запускает те же подзадачи. Через 100 мс оплата падает, и область сразу отменяется: резерв получает `interrupt()`.
4. Метод `join()` бросает `ExecutionException` в момент 106 мс, потому что ждать резерв уже незачем.

JEP 533 формулирует принцип структурной конкурентности:

- Источник: https://openjdk.org/jeps/533

> Structured concurrency derives from a simple principle: If a task splits into concurrent subtasks then they all return to the same place, namely the task's code block. In structured concurrency, subtasks work on behalf of a task. The task awaits the subtasks' results and monitors them for failures.

RU:

> Структурная конкурентность исходит из простого принципа: если задача делится на параллельные подзадачи, все они возвращаются в одно место — в блок кода задачи. В структурной конкурентности подзадачи работают от имени задачи. Задача ждёт результатов подзадач и следит за их сбоями.

**Правило:** подзадачи живут внутри блока задачи; сбой одной подзадачи отменяет остальные, и вызывающий поток не ждёт бесполезную работу.

---

## 2. open, fork, join, close

**Аналогия:**

Бригадир открывает наряд, раздаёт части, ждёт всех у себя и закрывает наряд. Закрыть наряд, пока кто-то ещё работает, нельзя: сначала бригадир всех останавливает и дожидается.

**Как это устроено в коде:**

- **Открыть наряд** — `StructuredTaskScope.open()`. Владельцем области становится поток, который вызвал `open`.
- **Раздать часть** — `scope.fork(callable)`. Метод запускает подзадачу на новом виртуальном потоке и возвращает объект `Subtask<T>`.
- **Ждать всех** — `scope.join()`. Метод блокирует владельца, пока подзадачи не завершатся по политике области.
- **Политика по умолчанию** — у `open()` без аргументов все подзадачи должны завершиться успешно. Первый сбой отменяет область, а `join()` бросает `ExecutionException`, у которого `getCause()` возвращает **exception** подзадачи.
- **Забрать результат** — `subtask.get()` после `join()`.
- **Закрыть наряд** — `close()`, который вызывает `try`-with-resources. Метод отменяет незавершённые подзадачи и ждёт их окончания.
- **Статус** — preview API в JDK 27. Код компилируют и запускают с флагом `--enable-preview`.

```java
try (var scope = StructuredTaskScope.open()) {
    // 400 мс
    Subtask<String> stock = scope.fork(() -> warehouse.reserve(orderId));

    // сбой через 100 мс
    Subtask<String> payment = scope.fork(() -> bank.authorize(orderId));

    scope.join();
    return stock.get() + ", " + payment.get();
}
// ExecutionException, getCause() — PaymentDeclinedException: карта отклонена: R-7
// через 106 ms; резерв на складе прерван
```

**Разбор:**

- Владелец запускает обе подзадачи сразу, каждую на своём виртуальном потоке.
- Через 100 мс оплата падает, область отменяется, и поток резерва получает `InterruptedException`.
- Метод `join()` бросает **exception** примерно через 100 мс, а не через 400 мс.
- До `return` выполнение не доходит. Метод `close()` гарантирует, что поток резерва завершён до выхода из блока.

![Сбой оплаты отменяет резерв на складе](images/05-failure-cancel.png)

**Что показывает рисунок:**

1. Поток-владелец `checkout` запускает через `fork()` резерв и оплату, а затем ждёт в `join()`.
2. Через 100 мс оплата завершается с `PaymentDeclinedException`.
3. Область отменяется и вызывает `interrupt()` у потока резерва. Резерв получает `InterruptedException` и завершается.
4. Метод `join()` бросает `ExecutionException`, а `getCause()` возвращает `PaymentDeclinedException`. Метод `close()` проверяет, что все подзадачи завершены.

JEP 533 описывает порядок работы:

- Источник: https://openjdk.org/jeps/533

> The general workflow of code using StructuredTaskScope is:
>
> 1. Open a new scope by calling one of the static open methods. The thread that opens the scope is the scope's owner.
> 2. Use the fork methods to fork subtasks in the scope.
> 3. Use the join method to join all of the scope's subtasks, as a unit. This may throw an exception.
> 4. Process the outcome.
> 5. Close the scope, usually implicitly via try-with-resources. This cancels the scope, if it is not already cancelled, thereby cancelling all of its remaining subtasks and waiting for them to terminate.
>
> In the handle() example, the zero-parameter open() factory method creates and opens a StructuredTaskScope that implements the default completion policy, which is to fail if any subtask fails.

RU:

> Общий порядок работы кода со StructuredTaskScope:
>
> 1. Открыть новую область вызовом одного из статических методов open. Поток, открывший область, — её владелец.
> 2. Методами fork запустить подзадачи в области.
> 3. Методом join дождаться всех подзадач области как единого целого. Он может бросить исключение.
> 4. Обработать результат.
> 5. Закрыть область, обычно неявно через try-with-resources. Это отменяет область, если она ещё не отменена, тем самым отменяя все оставшиеся подзадачи и дожидаясь их завершения.
>
> В примере handle() фабричный метод open() без параметров создаёт и открывает StructuredTaskScope с политикой завершения по умолчанию: сбой, если сбоит любая подзадача.

**Правило:** область открывают в `try`-with-resources, затем вызывают `fork`, `join` и только после этого читают результаты; по умолчанию первый сбой отменяет остальные подзадачи.

---

## 3. Политика завершения: Joiner

**Аналогия:**

Наряды бывают разные: «нужны все части», «хватит любой одной части», «соберите, что успеете, и покажите, что с каждой частью».

**Как это устроено в коде:**

- **Тип наряда** — объект `Joiner`, который передают в `StructuredTaskScope.open(joiner)`. `Joiner` решает, когда отменить область и что вернёт `join()`.
- **Фабрики `Joiner`:**

| Фабрика | Что вернёт `join()` | Когда область отменяется |
|---|---|---|
| `allSuccessfulOrThrow()` | `List<T>` результатов в порядке вызовов `fork` | при первом сбое; `join()` бросает `ExecutionException` |
| `anySuccessfulOrThrow()` | результат первой успешной подзадачи | при первом успехе; если все упали, `join()` бросает `ExecutionException` |
| `awaitAllSuccessfulOrThrow()` | `null`, результаты читают из `Subtask` | при первом сбое; `join()` бросает `ExecutionException` |
| `allUntil(predicate)` | `List<Subtask<T>>` в порядке вызовов `fork` | когда `predicate` вернул `true` для завершённой подзадачи; `join()` сам не бросает |

- **Состояние подзадачи** — метод `subtask.state()` возвращает одно из трёх значений:
  - `SUCCESS` — подзадача завершилась успешно, результат возвращает `get()`;
  - `FAILED` — подзадача упала, её **exception** возвращает `exception()`;
  - `UNAVAILABLE` — подзадача не успела завершиться, потому что область отменили раньше.
- **Новый `Joiner` на каждую область** — объект `Joiner` нельзя переиспользовать в другой области.

Адрес переводят в координаты у двух провайдеров: `north` отвечает за 500 мс, а `south` — за 120 мс.

```java
try (var scope = StructuredTaskScope.open(Joiner.<String>anySuccessfulOrThrow())) {
    // 500 мс
    scope.fork(() -> geo("north", address));

    // 120 мс
    scope.fork(() -> geo("south", address));

    return scope.join();
}
// south: 55.75, 37.62 через 127 ms; north прерван
```

Три склада проверяют остатки. Нужно остановиться на первом сбое, но увидеть, что стало с каждым складом. Склад 1 отвечает за 100 мс, склад 2 падает через 150 мс, склад 3 отвечает за 1000 мс.

```java
try (var scope = StructuredTaskScope.open(
        Joiner.<String>allUntil(subtask -> subtask.state() == Subtask.State.FAILED))) {
    // здесь три вызова fork, по одному на склад
    List<Subtask<String>> subtasks = scope.join();
}
// [SUCCESS, FAILED, UNAVAILABLE] через 153 ms
```

**Разбор:**

- В первом примере `south` ответил первым, поэтому область отменилась, и `north` получил `interrupt()`.
- Во втором примере склад 2 упал через 150 мс, и предикат вернул `true`. Область отменилась, поэтому склад 3 остался в состоянии `UNAVAILABLE`, а `join()` вернул список без **exception**.

Javadoc `StructuredTaskScope.Joiner` в Java SE 27 описывает `allUntil`:

- Источник: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/StructuredTaskScope.Joiner.html

> The Joiner does not cause the join() method to throw if subtasks fail or a configured timeout expires. … The join() method of a StructuredTaskScope opened with this Joiner returns a list of all subtasks, in the order that they were forked, when all subtasks complete or the scope is cancelled. The returned list may contain subtasks that completed (in the SUCCESS or FAILED state), or subtasks in the UNAVAILABLE state if they were forked or completed after the scope was cancelled.

RU:

> Этот Joiner не заставляет метод join() бросать исключение, если подзадачи упали или истёк заданный таймаут. … Метод join() области StructuredTaskScope, открытой с этим Joiner, возвращает список всех подзадач в порядке их запуска, когда все подзадачи завершились или область отменена. Список может содержать завершённые подзадачи (в состоянии SUCCESS или FAILED) или подзадачи в состоянии UNAVAILABLE, если они были запущены или завершились после отмены области.

JEP 533 требует новый `Joiner` для каждой области:

- Источник: https://openjdk.org/jeps/533

> When using any kind of Joiner, it is critical to create a new Joiner for each StructuredTaskScope. Joiner objects should never be used in different task scopes or re-used after a scope is closed.

RU:

> При использовании любого Joiner крайне важно создавать новый Joiner для каждой StructuredTaskScope. Объекты Joiner никогда не следует использовать в разных областях или повторно после закрытия области.

**Правило:** что вернёт `join()` и когда отменить остальные подзадачи, решает `Joiner`; для каждой области создают новый `Joiner`.

---

## 4. Таймаут

**Аналогия:**

У наряда есть срок. Если рабочие не успели, бригадир останавливает всех, кто ещё работает.

**Как это устроено в коде:**

- **Срок наряда** — второй аргумент `open`: функция `cf -> cf.withTimeout(Duration)`, которая настраивает область.
- **Срок истёк** — область отменяется, и незавершённые подзадачи получают `interrupt()`.
- **Что увидит владелец** — это зависит от `Joiner`:
  - с `open()` без аргументов и с фабриками `…OrThrow` метод `join()` бросает `ExecutionException`, а `getCause()` возвращает `CancelledByTimeoutException`;
  - с `allUntil` метод `join()` не бросает **exception** и возвращает подзадачи, а не успевшие подзадачи остаются в состоянии `UNAVAILABLE`.

```java
try (var scope = StructuredTaskScope.open(Joiner.<String>allSuccessfulOrThrow(),
        cf -> cf.withTimeout(Duration.ofMillis(200)))) {
    // 50 мс
    scope.fork(() -> history.load(userId));

    // 1000 мс
    scope.fork(() -> recommendations.load(userId));

    return scope.join();
}
// ExecutionException, getCause() — CancelledByTimeoutException, через 204 ms
```

JEP 533 описывает поведение при истечении таймаута:

- Источник: https://openjdk.org/jeps/533

> In this example, if the timeout expires before or while waiting in join() then the scope is cancelled, which cancels all incomplete subtasks, and join() throws an ExecutionException with a CancelledByTimeoutException as the cause.

RU:

> В этом примере, если таймаут истекает до или во время ожидания в join(), область отменяется, что отменяет все незавершённые подзадачи, и join() бросает ExecutionException с причиной CancelledByTimeoutException.

**Правило:** срок области задают через `withTimeout`; когда срок истекает, область отменяется, а реакцию владельца определяет `Joiner`.

---

## 5. Правила и наблюдаемость

**Аналогия:**

Раздавать части и ждать их может только бригадир своего наряда. Бейдж клиента видят все рабочие наряда. В журнале смены видно, какие рабочие относятся к какому наряду.

**Как это устроено в коде:**

- **Только бригадир** — `fork` и `join` вызывает поток-владелец. Если другой поток вызовет `fork`, метод бросит `WrongThreadException`.
- **Результат после ожидания** — если вызвать `subtask.get()` до `join()`, метод бросит `IllegalStateException`.
- **Бейдж клиента** — подзадачи видят привязки `ScopedValue` владельца, это разбирает тема 04.
- **Наряд внутри наряда** — подзадача может открыть свою область. Так получается дерево задач.
- **Журнал смены** — дамп потоков. В JSON-дампе потоки сгруппированы по областям, поэтому дерево задач видно:

  ```bash

  "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jcmd" <pid> Thread.dump_to_file -format=json threads.json
  ```

![Дерево задач: область checkout и вложенная область внутри оплаты](images/05-task-tree.png)

**Что показывает рисунок:**

1. Поток-владелец `checkout(orderId)` открывает область и запускает в ней две подзадачи: резерв на складе и оплату.
2. Подзадача оплаты сама открывает вложенную область и запускает в ней списание в банке и проверку антифрода.
3. Каждая область ждёт свои подзадачи в `close()`. Поэтому, когда `checkout` выходит из блока, все потоки всего дерева уже завершены.

JEP 533 описывает иерархию областей и дамп потоков:

- Источник: https://openjdk.org/jeps/533

> A subtask can create its own StructuredTaskScope to fork its own subtasks, thus creating a hierarchy of scopes. That hierarchy is reflected in the code's block structure, which confines the lifetimes of the subtasks: All of the subtasks' threads are guaranteed to have terminated once the scope is closed, and no thread is left behind when the block exits.
>
> …
>
> We extend the JSON thread-dump format added for virtual threads to show how StructuredTaskScopes group threads into a hierarchy

RU:

> Подзадача может создать свою StructuredTaskScope и запустить в ней свои подзадачи, образуя иерархию областей. Эта иерархия отражена в блочной структуре кода, которая ограничивает время жизни подзадач: после закрытия области все потоки подзадач гарантированно завершены, и при выходе из блока ни один поток не остаётся.
>
> …
>
> Мы расширяем формат JSON-дампа потоков, добавленный для виртуальных потоков, чтобы показать, как StructuredTaskScope группируют потоки в иерархию

Javadoc метода `StructuredTaskScope.fork` в Java SE 27 называет **exception** для чужого потока:

- Источник: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/StructuredTaskScope.html

> WrongThreadException - if the current thread is not the scope owner

RU:

> WrongThreadException — если текущий поток не является владельцем области.

**Правило:** `fork` и `join` вызывает только поток-владелец, `get()` вызывают только после `join()`, а подзадачи видят `ScopedValue` владельца.

---

## Вопросы для интервью

1. Метод `checkout` отправляет в `ExecutorService` резерв на складе (400 мс) и оплату, которая через 100 мс падает с `PaymentDeclinedException`. Затем метод вызывает `stock.get()` и `payment.get()`. Через сколько метод узнает о сбое оплаты и что всё это время делает поток резерва?
2. Тот же `checkout` переписали на `StructuredTaskScope.open()` с двумя вызовами `fork` и `join()`. Что произойдёт с резервом в момент сбоя оплаты и через сколько `join()` бросит **exception**?
3. Карточка клиента собирается из профиля и списка заказов в `StructuredTaskScope`. Разработчик вызывает `profile.get()` сразу после `fork`, ещё до `join()`. Что произойдёт и почему API так устроен?
4. Курс валют можно взять с любого из трёх зеркал, а зеркала отвечают за 80, 300 и 700 мс. Какую фабрику `Joiner` выбрать, что вернёт `join()` и что станет с двумя медленными зеркалами?
5. Панель оператора собирает четыре виджета и должна ответить за 300 мс. Если виджет не успел или упал, на его месте нужен прочерк, а не ошибка всей панели. Какую комбинацию `Joiner` и таймаута выбрать и в каком состоянии окажутся не успевшие виджеты?
6. Область открыта как `open(Joiner.allSuccessfulOrThrow(), cf -> cf.withTimeout(Duration.ofMillis(200)))`, а одна из подзадач работает секунду. Что бросит `join()` через 200 мс и что вернёт `getCause()`?
7. Подзадача, запущенная через `fork`, сама пытается вызвать `scope.fork(...)` на области владельца, чтобы добавить ещё одну загрузку. Что произойдёт и как правильно запустить вложенные подзадачи?
8. Внутри привязки `TENANT = "shop-42"` владелец открыл `StructuredTaskScope` и запустил подзадачу, которая пишет в журнал аудита. Увидит ли подзадача арендатора? Как в работающем сервисе посмотреть, какие потоки к какой области относятся?

---

**Практика:** [05-structured-concurrency-tasks.md](05-structured-concurrency-tasks.md)
