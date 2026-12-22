# Тема 04. ScopedValue: контекст запроса

> **Статус:** теория · **Дальше:** интервью в чате, затем [практика](04-scoped-values-tasks.md)

Команды `java`, `jfr` и `jcmd` в этой теме запускайте JDK 27. Голый `java` в терминале — это JDK 17 из `C:\jdk-17\bin`. Пишите полный путь: `"C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\java"`.

Тема объясняет, как передать контекст запроса (пользователя, арендатора, id трассировки) в глубину вызовов без параметров. `ThreadLocal` решает эту задачу, но позволяет менять значение откуда угодно и хранит значение дольше запроса. `ScopedValue` привязывает значение только на время одного вызова и не даёт его изменить. В конце тема разбирает, когда `ThreadLocal` всё ещё уместен.

---

## Оглавление

- [1. Контекст запроса и ThreadLocal](#1-контекст-запроса-и-threadlocal)
- [2. Привязка на время вызова](#2-привязка-на-время-вызова)
- [3. Вложенная привязка](#3-вложенная-привязка)
- [4. Дочерние потоки](#4-дочерние-потоки)
- [5. Когда ThreadLocal уместен](#5-когда-threadlocal-уместен)
- [Вопросы для интервью](#вопросы-для-интервью)

---

## 1. Контекст запроса и ThreadLocal

**Аналогия:**

К заказу прикреплён бейдж клиента, поэтому любой работник видит, чей это заказ. Передавать имя клиента каждому работнику на словах не нужно.

Если бейдж — наклейка на машину, её может переклеить кто угодно. Забытая наклейка уедет со следующим заказом.

**Как это устроено в коде:**

- **Бейдж** — контекст запроса: пользователь, арендатор (**tenant**), id трассировки. Методы в глубине вызовов нуждаются в контексте, но передавать его параметром через все методы неудобно.
- **Наклейка на машину** — `ThreadLocal`. У `ThreadLocal` три проблемы:
  - **переклеить может кто угодно** — у `ThreadLocal` есть метод `set()`, поэтому любой код меняет значение в любой момент;
  - **забытая наклейка** — значение живёт, пока жив поток или пока код не вызвал `remove()`. В пуле поток переходит к следующей задаче вместе со старым значением;
  - **копия на каждую машину** — `InheritableThreadLocal` копирует значения родителя в каждый дочерний поток. С миллионом виртуальных потоков это дорого.

Пример утечки в пуле из одного платформенного потока:

```java
static final ThreadLocal<String> USER = new ThreadLocal<>();

try (var pool = Executors.newFixedThreadPool(1)) {
    // задача пользователя anna забыла вызвать remove()
    pool.submit(() -> USER.set("anna")).get();

    // следующая задача выполняется на том же потоке пула
    System.out.println(pool.submit(() -> USER.get()).get());
}
// anna
```

**Разбор:**

- Первая задача записала `anna` в `USER` и не вызвала `remove()`.
- Пул отдал тот же поток второй задаче, и вторая задача прочитала чужого пользователя `anna`.

JEP 506 называет три проблемы `ThreadLocal`:

- Источник: https://openjdk.org/jeps/506

> Unconstrained mutability — Every thread-local variable is mutable: Any code that can call the get method of a thread-local variable can call the set method of that variable at any time.
>
> …
>
> Unbounded lifetime — Once a thread's copy of a thread-local variable is set via the set method, the value to which it was set is retained for the lifetime of the thread, or until code in the thread calls the remove method.
>
> …
>
> Expensive inheritance — The overhead of thread-local variables may be worse when using large numbers of threads, because thread-local variables of a parent thread can be inherited by child threads.

RU:

> Неограниченная изменяемость — каждая thread-local переменная изменяема: любой код, который может вызвать её метод get, может в любой момент вызвать и метод set.
>
> …
>
> Неограниченное время жизни — после того как копия thread-local переменной в потоке задана методом set, значение хранится всё время жизни потока или пока код в потоке не вызовет метод remove.
>
> …
>
> Дорогое наследование — накладные расходы thread-local переменных могут быть выше при большом числе потоков, потому что thread-local переменные родительского потока могут наследоваться дочерними.

**Правило:** для контекста запроса `ThreadLocal` изменяем, живёт дольше запроса и дорого копируется в дочерние потоки; с миллионами виртуальных потоков эти проблемы заметнее.

---

## 2. Привязка на время вызова

**Аналогия:**

Бейдж выдают, когда заказ поступает в работу, и забирают, когда заказ закрыт. Пока заказ в работе, бейдж можно только прочитать, а переписать нельзя.

**Как это устроено в коде:**

- **Бейдж** — `ScopedValue<T>`. Обычно это поле `private static final`, которое создаёт `ScopedValue.newInstance()`.
- **Выдать бейдж** — `ScopedValue.where(KEY, value)`, а затем один из методов:
  - `run(Runnable)` выполняет код без результата;
  - `call(CallableOp)` выполняет код и возвращает результат.
- **Прочитать** — `KEY.get()`. Если значение не привязано, метод бросает `NoSuchElementException`.
- **Проверить** — `KEY.isBound()` отвечает, привязано ли значение, а `KEY.orElse(other)` возвращает `other`, если значение не привязано.
- **Забрать бейдж** — после выхода из `run` или `call` привязка исчезает сама. Метода `remove()` у `ScopedValue` нет, и он не нужен.
- **Статус** — окончательный API начиная с JDK 25, флаг `--enable-preview` не нужен.

```java
static final ScopedValue<String> TENANT = ScopedValue.newInstance();

static String log(String message) {
    return TENANT.orElse("—") + " | " + message;
}

System.out.println(log("старт"));
// — | старт

String answer = ScopedValue.where(TENANT, "shop-42").call(() -> {
    System.out.println(log("заказ принят"));
    return "ok";
});
// shop-42 | заказ принят

System.out.println(answer + " " + TENANT.isBound());
// ok false

TENANT.get();
// NoSuchElementException: ScopedValue not bound
```

**Разбор:**

- Метод `log` не получает арендатора параметром, но видит его, пока выполняется `call`.
- После выхода из `call` привязки нет. Поэтому `orElse` возвращает значение по умолчанию, а `get()` бросает **exception**.
- Значение задаётся один раз при вызове `where`. Метода `set` нет, поэтому код глубже по стеку не может подменить арендатора.

JEP 506 определяет scoped value:

- Источник: https://openjdk.org/jeps/506

> A scoped value is a container object that allows a data value to be safely and efficiently shared by a method with its direct and indirect callees within the same thread, and with child threads, without resorting to method parameters.
>
> …
>
> Unlike a thread-local variable, a scoped value is written once, and is available only for a bounded period during execution of the thread.

RU:

> Scoped value — это объект-контейнер, который позволяет методу безопасно и эффективно делиться значением со своими прямыми и косвенными вызываемыми методами в том же потоке и с дочерними потоками, не прибегая к параметрам методов.
>
> …
>
> В отличие от thread-local переменной, scoped value записывается один раз и доступна только в течение ограниченного периода выполнения потока.

**Правило:** `ScopedValue` привязывают через `where(...).run(...)` или `where(...).call(...)`; внутри вызова значение только читают, а после выхода привязка снимается сама.

---

## 3. Вложенная привязка

**Аналогия:**

Посреди заказа его на время передают в бухгалтерию, и на этот шаг выдают бейдж «бухгалтерия». После шага снова действует бейдж клиента.

**Как это устроено в коде:**

- **Временный бейдж** — вложенный вызов `where(KEY, other).run(...)` внутри кода, где `KEY` уже привязан.
- **На этот шаг** — новое значение видят только методы, вызванные внутри вложенного `run`.
- **После шага** — после выхода из вложенного `run` снова действует внешнее значение. Метод, который сделал вложенную привязку, сам продолжает видеть старое значение: новое значение получают только вызванные им методы.

```java
ScopedValue.where(TENANT, "shop-42").run(() -> {
    System.out.println(log("заказ принят"));
    // shop-42 | заказ принят

    ScopedValue.where(TENANT, "billing").run(() ->
            System.out.println(log("счёт выставлен")));
    // billing | счёт выставлен

    System.out.println(log("ответ отправлен"));
    // shop-42 | ответ отправлен
});
```

![Вложенная привязка TENANT действует только внутри своего run](images/04-scoped-nesting.png)

**Что показывает рисунок:**

1. Внешний серый блок — код вне привязки. Здесь `TENANT` не привязан, и `orElse("—")` возвращает прочерк.
2. Синий блок — вызов `where(TENANT, "shop-42").run(...)`. Внутри этого блока `log` печатает `shop-42`.
3. Жёлтый блок — вложенный вызов `where(TENANT, "billing").run(...)`. Только внутри жёлтого блока `log` печатает `billing`.
4. После выхода из жёлтого блока снова действует значение синего блока, поэтому последняя строка печатает `shop-42`.

JEP 506 описывает вложенную привязку:

- Источник: https://openjdk.org/jeps/506

> Notice how the "goodbye" binding is in effect only inside the nested scope. … The body of bar cannot change the binding seen by that method itself but can change the binding seen by its callees. After foo exits, X reverts to being unbound. This nesting guarantees a bounded lifetime for sharing of the new value.

RU:

> Обратите внимание: привязка "goodbye" действует только внутри вложенной области. … Тело bar не может изменить привязку, которую видит сам этот метод, но может изменить привязку, которую видят вызываемые им методы. После выхода из foo X снова не привязан. Такая вложенность гарантирует ограниченное время жизни для нового значения.

**Правило:** чтобы части вызовов увидели другое значение, делают вложенную привязку; после неё снова действует внешнее значение.

---

## 4. Дочерние потоки

**Аналогия:**

Если заказ делят на части для нескольких машин через диспетчерскую, бейдж клиента видят все части. Если отдать часть заказа в чужую контору, бейдж туда не попадёт.

**Как это устроено в коде:**

- **Диспетчерская** — `StructuredTaskScope`, которую разбирает тема 05. Подзадачи, запущенные методом `fork`, видят привязки потока, который открыл область. JDK не копирует значения: дочерний поток читает те же привязки.
- **Чужая контора** — executor, в том числе `newVirtualThreadPerTaskExecutor()`. Потоки executor не видят привязки потока, который отправил задачу.

```java
ScopedValue.where(TENANT, "shop-42").run(() -> {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        System.out.println("executor: " + executor.submit(() -> TENANT.isBound()).get());
    }
    // executor: false

    try (var scope = StructuredTaskScope.open()) {
        Subtask<String> tenant = scope.fork(() -> TENANT.get());
        scope.join();
        System.out.println("scope: " + tenant.get());
    }
    // scope: shop-42
});
```

Код упрощён: в реальном коде `run` принимает `Runnable`, и проверяемые **exception** внутри лямбды нужно обработать.

![Привязки видны в подзадачах StructuredTaskScope и не видны в задачах executor](images/04-inheritance.png)

**Что показывает рисунок:**

1. Поток запроса привязал `TENANT = shop-42`.
2. Подзадачи, запущенные через `fork()` в `StructuredTaskScope`, читают `TENANT.get()` и получают `shop-42`.
3. Задача, отправленная через `submit()` в `ExecutorService`, не видит привязку, и `TENANT.isBound()` возвращает `false`.

JEP 506 описывает наследование привязок:

- Источник: https://openjdk.org/jeps/506

> Scoped values in the parent thread are automatically inherited by child threads created with StructuredTaskScope. Code in a child thread can use bindings established for a scoped value in the parent thread with minimal overhead. Unlike with thread-local variables, there is no copying of a parent thread's scoped value bindings to the child thread.

RU:

> Scoped values родительского потока автоматически наследуются дочерними потоками, созданными через StructuredTaskScope. Код в дочернем потоке может использовать привязки, установленные в родительском потоке, с минимальными накладными расходами. В отличие от thread-local переменных, привязки родительского потока не копируются в дочерний.

**Правило:** привязки `ScopedValue` видят подзадачи `StructuredTaskScope`, а потоки executor их не видят.

---

## 5. Когда ThreadLocal уместен

**Аналогия:**

Бейдж подходит, когда сведения передают только вниз: от того, кто принял заказ, к тем, кто его выполняет. Если работник в конце цепочки должен оставить записку для того, кто стоит в начале, бейдж не поможет.

**Как это устроено в коде:**

- **Сведения только вниз** — передача неизменяемых данных от вызывающего метода к вызываемым. Для этого `ScopedValue` подходит лучше, чем `ThreadLocal`.
- **Записка наверх** — метод глубоко в стеке вызывает `ThreadLocal.set`, чтобы далёкий вызывающий метод потом прочитал значение. `ScopedValue` так не умеет, поэтому такой код остаётся на `ThreadLocal`.
- **Кэш дорогого объекта** — `ThreadLocal` исторически хранил по объекту на поток, например `SimpleDateFormat`. С виртуальными потоками этот кэш не работает (тема 02), а `SimpleDateFormat` заменяет общий `DateTimeFormatter` в поле `static final`.

JEP 506 говорит, когда переходить на `ScopedValue` и когда переход невозможен:

- Источник: https://openjdk.org/jeps/506

> In general, we advise migration to scoped values when the purpose of a thread-local variable aligns with the goal of a scoped value: one-way transmission of unchanging data. If a codebase uses thread-local variables in a two-way fashion — where a callee deep in the call stack transmits data to a faraway caller via ThreadLocal.set — or in a completely unstructured fashion, then migration is not an option.
>
> There are a few scenarios that favor thread-local variables. An example is caching objects that are expensive to create and use.
>
> …
>
> (Today, though, any code caching a SimpleDateFormat object could move to using the newer java.util.time.DateTimeFormatter , which can be stored in a static final field and shared between threads.)

RU:

> В целом мы советуем переходить на scoped values, когда назначение thread-local переменной совпадает с целью scoped value: односторонней передачей неизменяемых данных. Если код использует thread-local переменные в обе стороны — когда вызываемый метод глубоко в стеке передаёт данные далёкому вызывающему через ThreadLocal.set — или совсем неструктурированно, переход невозможен.
>
> Есть несколько сценариев, в которых thread-local переменные предпочтительнее. Пример — кэширование объектов, которые дорого создавать и использовать.
>
> …
>
> (Впрочем, сегодня любой код, кэширующий объект SimpleDateFormat, может перейти на более новый java.util.time.DateTimeFormatter, который можно хранить в поле static final и разделять между потоками.)

**Правило:** контекст, который передают только вниз и не меняют, переносят в `ScopedValue`; данные, которые вызываемый метод передаёт наверх через `set`, остаются в `ThreadLocal`.

---

## Вопросы для интервью

1. Сервис хранит текущего пользователя в `ThreadLocal<String> USER` и обрабатывает запросы на пуле из 20 платформенных потоков. Запрос пользователя `anna` записал `USER.set("anna")` и упал раньше, чем вызвал `remove()`. Что увидит следующий запрос, который получит тот же поток пула, и почему?
2. Сервис переводят с пула на виртуальный поток на запрос, а контекст пользователя оставляют в `InheritableThreadLocal`. Каждый запрос запускает пять дочерних потоков. Какая проблема `ThreadLocal` при этом становится заметнее и почему?
3. Метод `handle` выполняет `ScopedValue.where(USER, "vera").run(() -> audit.write("закрыть смену"))`. Метод `audit.write` в глубине вызовов читает `USER.get()`. Что прочитает `audit.write` и что вернёт `USER.isBound()` после выхода из `run`?
4. Метод `report` читает арендатора через `TENANT.get()`, а его вызвали из фонового потока, где привязки нет. Что произойдёт и как написать `report`, чтобы он печатал прочерк вместо арендатора в таком вызове?
5. Внутри привязки `USER = "vera"` разработчик хочет, чтобы один служебный шаг закрытия дня выполнился от имени `system`, а остальные шаги — от имени `vera`. Как это сделать без метода `set` и какое значение увидит код после служебного шага?
6. Внутри привязки `TENANT = "shop-42"` код запускает две загрузки через `newVirtualThreadPerTaskExecutor()` и ещё две — через `StructuredTaskScope.fork`. Какие из четырёх задач увидят `shop-42` и почему?
7. Библиотека валидации в глубине стека вызывает `ERRORS.set(list)` на `ThreadLocal`, а контроллер наверху потом читает этот список. Можно ли перевести такой код на `ScopedValue`? Почему?

---

**Практика:** [04-scoped-values-tasks.md](04-scoped-values-tasks.md)
