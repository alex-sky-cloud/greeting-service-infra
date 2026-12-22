# Тема 03. Разбор ошибок: как читать событие pinning

> **К практике:** [03-locks-pinning-tasks.md](03-locks-pinning-tasks.md), задача 1, второй тест · **Конспект:** [03-locks-pinning.md](03-locks-pinning.md), раздел 4

Документ разбирает падение теста `T03PayTest.manyAccounts`. Тест требует, чтобы **JFR** (`Java Flight Recorder`) не записал ни одного события `jdk.VirtualThreadPinned`. На холодном запуске событие всё же появляется. Как запустить именно этот тест и открыть запись **JFR** — в разделе ниже. Дальше — как читать поля и стек и почему это не ошибка в `synchronized` метода `pay`.

## Оглавление

- [Как запустить один тест и увидеть событие в JFR](#как-запустить-один-тест-и-увидеть-событие-в-jfr)
- [Что напечатал JFR и с чего его читать](#что-напечатал-jfr-и-с-чего-его-читать)
- [Разбор полей](#разбор-полей)
- [Как читать stackTrace](#как-читать-stacktrace)
- [В чём причина](#в-чём-причина)
- [Почему упало в этот раз](#почему-упало-в-этот-раз)
- [Как исправить](#как-исправить)
- [Чем это не является](#чем-это-не-является)
- [Как разбирать следующее такое событие](#как-разбирать-следующее-такое-событие)

---

## Как запустить один тест и увидеть событие в JFR

Нужен второй тест класса `T03PayTest`, метод `manyAccounts`. Весь класс запускать не надо: первый тест уже вызывает `pay`, JVM загружает класс `Slow`, и короткого **pinning** при загрузке может не быть.

Класс `PinnedEvents` на время теста включает запись **JFR** с порогом `0` и после остановки кладёт файл `virtual-threads-study/build/pinned-events.jfr`. Этот файл можно смотреть той же командой `jfr print`, что в конспекте.

### 1. Запустить только `manyAccounts`

В IntelliJ откройте `src/test/java/com/example/vtcourse/t03/payments/T03PayTest.java` и нажмите зелёную стрелку слева от метода `manyAccounts`, не слева от класса.

Из **Git Bash** тот же один метод. Путь начинается с `/d/`, это не WSL:

```bash

cd /d/Project_infra/greeting-service-infra/virtual-threads-study
./gradlew test --tests "com.example.vtcourse.t03.payments.T03PayTest.manyAccounts"
```

Если события есть, тест красный. В панели Test Results IntelliJ и в выводе Gradle уже напечатано событие `jdk.VirtualThreadPinned` — это данные из **JFR**.

### 2. Открыть ту же запись через Java Flight Recorder

После прогона файл лежит здесь: `D:\Project_infra\greeting-service-infra\virtual-threads-study\build\pinned-events.jfr`.

Печать только событий `jdk.VirtualThreadPinned` со стеком:

```bash

cd /d/Project_infra/greeting-service-infra/virtual-threads-study
"/c/Users/sky/.jdks/openjdk-27.0.1.1/bin/jfr" print --events jdk.VirtualThreadPinned --stack-depth 12 build/pinned-events.jfr
```

Флаг `--events` оставляет в выводе только закрепление. Флаг `--stack-depth 12` печатает достаточно кадров, чтобы были видны `pay`, `record` и `ClassLoader.loadClass`.

Встроенный **Profiler** IntelliJ этот файл не откроет. **Open Snapshot** ждёт снимок профайлера с CPU-сэмплами. `pinned-events.jfr` содержит только события `jdk.VirtualThreadPinned`, поэтому IntelliJ пишет `Cannot import the profiler dump: java.lang.IllegalArgumentException: Failed requirement.`

Чтобы смотреть `.jfr` графически внутри IntelliJ, поставьте плагин [Java JFR Profiler](https://plugins.jetbrains.com/plugin/20937-java-jfr-profiler). Установка и настройка — в [Установка и настройка Java JFR Profiler.md](../../../profiling-study/docs/Установка%20и%20настройка%20Java%20JFR%20Profiler.md). Как в просмотрщике найти `duration`, `blockingOperation` и `pinnedReason` — в [Просмотр pinning в Java JFR Profiler.md](../../../profiling-study/docs/Просмотр%20pinning%20в%20Java%20JFR%20Profiler.md). Открывайте `pinned-events.jfr` из дерева проекта, не через **Profiler → Open Snapshot**.

Если событий нет, `jfr print` ничего не печатает: класс `Slow` к моменту замера уже был загружен, либо **pinning** не случился. Тогда запустите снова только `manyAccounts`, без первого теста.

---

## Что напечатал JFR и с чего его читать

После красного `manyAccounts` или после `jfr print` на экране появляется блок с именем `jdk.VirtualThreadPinned`. Это одна запись **JFR**: один виртуальный поток один раз не смог отпустить **carrier**. Ниже — такая запись с холодного запуска второго теста задачи 1.

```text

jdk.VirtualThreadPinned {
  startTime = 18:43:02.552
  duration = 0.204 ms
  blockingOperation = "Contended monitor enter"
  pinnedReason = "Freeze or preempt failed (2)"
  carrierThread = "ForkJoinPool-1-worker-5" (javaThreadId = 84)
  eventThread = "" (javaThreadId = 48, virtual)
  stackTrace = [
    jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(String, boolean) line: 590
    jdk.internal.loader.BuiltinClassLoader.loadClass(String, boolean) line: 578
    java.lang.ClassLoader.loadClass(String) line: 502
    com.example.vtcourse.t03.payments.ledger.PaymentLedger.record(String, long) line: 31
    com.example.vtcourse.t03.payments.service.T03PaymentService.pay(Account, long) line: 28
    ...
  ]
}
```

В блоке две части. Сверху до слова `stackTrace` стоят поля события: у каждого поля имя слева и значение справа. Снизу, в квадратных скобках после `stackTrace =`, идёт список методов.

Поля читают первыми, потому что по ним уже видно, что случилось, ещё до списка методов. В этой записи поля такие:

- `startTime = 18:43:02.552` — **pinning** начался в `18:43:02.552`.
- `duration = 0.204 ms` — виртуальный поток держал **carrier** `0,204` мс.
- `blockingOperation = "Contended monitor enter"` — поток в этот момент ждал вход в `synchronized`, чей **монитор** был занят.
- `pinnedReason = "Freeze or preempt failed (2)"` — **unmount** не вышел. Число `(2)` в этой строке — код отказа. Почему отказ, даёт `stackTrace` ниже: сверху `loadClass`, снизу `record` и `pay`.
- `carrierThread = "ForkJoinPool-1-worker-5"` — занят был **carrier** с именем `ForkJoinPool-1-worker-5` из **ForkJoinPool** планировщика виртуальных потоков.
- `eventThread = "" (… virtual)` — закрепился виртуальный поток без имени.

Список `stackTrace` читают после полей. Первая строка списка — метод, который выполняется сейчас: здесь это `BuiltinClassLoader.loadClassOrNull` на строке 590. Последние строки списка — ваш код: `PaymentLedger.record` на строке 31 и `T03PaymentService.pay` на строке 28.

В одном прогоне таких блоков несколько. У соседних `startTime` отличается на миллисекунду, от `18:43:02.552` до `18:43:02.553`. У `duration` значения от `0,204` до `0,729` мс. Запись **JFR** в тесте идёт с порогом `0`, поэтому в журнал попадает и такое короткое закрепление. Порог по умолчанию в рабочей JVM — 20 мс, эти события туда не попали бы.

Подробный смысл каждого поля — в следующем разделе. Как идти по строкам `stackTrace` — в разделе про стек.

---

## Разбор полей

### startTime

В консоли:

```text

  startTime = 18:43:02.552
  duration = 0.204 ms
```

Это момент, когда начался **pinning**. Соседние блоки в том же выводе отличаются на миллисекунду, от `18:43:02.552` до `18:43:02.553`. Несколько виртуальных потоков попали в одно место почти одновременно.

### duration

В консоли:

```text

  duration = 0.204 ms
  blockingOperation = "Contended monitor enter"
```

Виртуальный поток держал **carrier** `0,204` мс. Запись в `PaymentLedger` ждёт 100 мс. Если бы **pinning** шёл из этой записи, здесь стояло бы около `100 ms`, а не `0.204 ms`.

### blockingOperation = `"Contended monitor enter"`

В консоли поле и вершина стека рядом:

```text

  blockingOperation = "Contended monitor enter"
  pinnedReason = "Freeze or preempt failed (2)"
  stackTrace = [
    jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(String, boolean) line: 590
```

Поток ждал вход в `synchronized`, чей **монитор** уже занят. Это не **монитор** объекта `Account` в `pay`. В консоли первая строка стека — `BuiltinClassLoader.loadClassOrNull`, не `T03PaymentService.pay`. Поток ждёт **монитор** загрузки класса внутри **ClassLoader**.

Кадр `pay` в той же распечатке ниже и не на вершине:

```text

    com.example.vtcourse.t03.payments.ledger.PaymentLedger.record(String, long) line: 31
    com.example.vtcourse.t03.payments.service.T03PaymentService.pay(Account, long) line: 28
```

### pinnedReason = `"Freeze or preempt failed (2)"`

В консоли:

```text

  pinnedReason = "Freeze or preempt failed (2)"
  carrierThread = "ForkJoinPool-1-worker-5" (javaThreadId = 84)
```

Число в скобках — `2`. JVM пыталась снять виртуальный поток с **carrier** (**unmount**) и не смогла.

Почему отказ — в том же блоке, в `stackTrace`:

```text

    jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(String, boolean) line: 590
    java.lang.ClassLoader.loadClass(String) line: 502
    com.example.vtcourse.t03.payments.ledger.PaymentLedger.record(String, long) line: 31
```

Сверху `loadClass`, снизу `record`. В `record` вызова `loadClass` нет. Между этими строками JVM резолвит класс `Slow` и кладёт свой кадр стека JVM. Из‑за этого кадра **unmount** не вышел, и **JFR** записал `(2)`.

### carrierThread

В консоли:

```text

  carrierThread = "ForkJoinPool-1-worker-5" (javaThreadId = 84)
  eventThread = "" (javaThreadId = 48, virtual)
```

Занят был **carrier** с именем `ForkJoinPool-1-worker-5` из **ForkJoinPool** планировщика виртуальных потоков. Число `84` — идентификатор этого платформенного потока, а не число **carrier**.

### eventThread

В консоли:

```text

  eventThread = "" (javaThreadId = 48, virtual)
  stackTrace = [
```

Закрепился виртуальный поток. Пустые кавычки `""` — имени не было. Слово `virtual` отличает его от **carrier**.

### stackTrace

В консоли это список после `stackTrace =`. Как читать строки — в следующем разделе.

---

## Как читать stackTrace

В консоли верх списка — что выполняется сейчас, низ — кто вызвал:

```text

    jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(String, boolean) line: 590
    jdk.internal.loader.BuiltinClassLoader.loadClass(String, boolean) line: 578
    java.lang.ClassLoader.loadClass(String) line: 502
    com.example.vtcourse.t03.payments.ledger.PaymentLedger.record(String, long) line: 31
    com.example.vtcourse.t03.payments.service.T03PaymentService.pay(Account, long) line: 28
```

Между `ClassLoader.loadClass` и `PaymentLedger.record` вызова `loadClass` в Java-коде нет: его вставила JVM. Этот кадр стека JVM **JFR** в списке Java-кадров не печатает.

```plantuml

@startuml
skinparam dpi 140
skinparam defaultFontSize 18
skinparam shadowing false
skinparam roundCorner 12
skinparam backgroundColor #FFFFFF
skinparam rectangleBorderColor #90A4AE
skinparam rectangleFontSize 18

title Call stack в момент события. Верх — сейчас, низ — кто вызвал

rectangle "BuiltinClassLoader.loadClassOrNull, строка 590\nсейчас: ждёт монитор загрузки класса" as top #FFCDD2
rectangle "BuiltinClassLoader.loadClass" as a #FFECB3
rectangle "ClassLoader.loadClass" as b #FFECB3
rectangle "кадр стека JVM: резолв класса Slow\nв списке Java-кадров его нет" as jvm #FFF59D
rectangle "PaymentLedger.record, строка 31\nSlow.call — первое обращение к классу Slow" as rec #BBDEFB
rectangle "T03PaymentService.pay, строка 28\nledger.record внутри synchronized (account)" as pay #C8E6C9

top -down-> a
a -down-> b
b -down-> jvm
jvm -down-> rec
rec -down-> pay
@enduml
```

Что видно по шагам, если идти снизу вверх.

1. Низ консоли — ваш `pay`:

```text

    com.example.vtcourse.t03.payments.service.T03PaymentService.pay(Account, long) line: 28
```

Строка 28 вызвала `ledger.record` внутри `synchronized (account)`.

2. Над ним `record`:

```text

    com.example.vtcourse.t03.payments.ledger.PaymentLedger.record(String, long) line: 31
    com.example.vtcourse.t03.payments.service.T03PaymentService.pay(Account, long) line: 28
```

Строка 31 — первое обращение к классу `Slow`: `Slow.call(overall, WRITE_MILLIS)`. Класс `Slow` к этому моменту JVM ещё не загрузила.

3. Над `record` в консоли сразу `loadClass`, хотя в `record` этого вызова нет:

```text

    java.lang.ClassLoader.loadClass(String) line: 502
    com.example.vtcourse.t03.payments.ledger.PaymentLedger.record(String, long) line: 31
```

Между этими двумя строками лежит кадр стека JVM. **JFR** его не печатает.

4. Верх консоли — загрузчик:

```text

    jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(String, boolean) line: 590
    jdk.internal.loader.BuiltinClassLoader.loadClass(String, boolean) line: 578
    java.lang.ClassLoader.loadClass(String) line: 502
```

Внутри загрузчика стоит `synchronized` на **мониторе** загрузки этого класса. Сейчас поток стоит на входе в этот **монитор**. Поэтому вершина — `loadClassOrNull`, а не `Thread.sleep` и не `synchronized (account)`.

---

## В чём причина

Это не ошибка синхронизации в методе `pay`. Это разовая гонка при первой загрузке класса на строке 31 метода `PaymentLedger.record`.

Произошло следующее:

1. Несколько виртуальных потоков одновременно впервые дошли до строки 31 `PaymentLedger.record`.
2. Там используется класс `Slow`, который JVM ещё не успела загрузить.
3. JVM из своего внутреннего кода вызвала `ClassLoader.loadClass` и положила свой служебный кадр на **call stack** каждого из этих потоков.
4. Один поток первым захватил внутренний `synchronized`-**монитор** в `BuiltinClassLoader.loadClassOrNull`. Остальные на доли миллисекунды ждут этот **монитор**. В консоли это те же две строки:

```text

  duration = 0.204 ms
  blockingOperation = "Contended monitor enter"
    jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(String, boolean) line: 590
```

5. Сам по себе `synchronized` на JDK 27 умеет делать **unmount**. Из‑за кадра стека JVM между `loadClass` и `record` заморозить стек не получилось. В консоли это `(2)` и короткий `duration`:

```text

  duration = 0.204 ms
  pinnedReason = "Freeze or preempt failed (2)"
```

После того как класс загружен один раз, повторно эта ситуация не возникает. Если перед вторым тестом уже отработал первый, класс `Slow` часто уже загружен, и событие может не появиться.

---

## Почему упало в этот раз

`Class.forName(Slow.class.getName())` уже стояла, тест всё равно красный. В консоли уже не `loadClass` класса `Slow`.

Виртуальный поток — не строка с `NamedVirtualThreads.executor`. Тело потока — лямбда, которую `payFromEach` отдаёт в `submit`. Её и выполняет `pay-11`.

```text

            answers.add(executor.submit(() -> service.pay(account, PAYMENT)));
```

`service.pay` вызывается уже на виртуальном потоке, после старта. Не до него. `pay` вызывает `ledger.record`. `record` делает склейку. **JFR** пишет событие на том же потоке:

```text

  eventThread = "pay-11" (javaThreadId = 56, virtual)
```

Слово `virtual` в этой строке — это поток из `payFromEach`, не поток теста.

Блок такой:

```text

jdk.VirtualThreadPinned {
  startTime = 20:50:08.076 (2026-12-21)
  duration = 0,00692 ms
  blockingOperation = "Contended monitor enter"
  pinnedReason = "Native or VM frame on stack"
  carrierThread = "ForkJoinPool-1-worker-5" (javaThreadId = 176)
  eventThread = "pay-11" (javaThreadId = 56, virtual)
  stackTrace = [
    java.util.concurrent.ConcurrentHashMap.putVal(Object, Object, boolean) line: 1046
    java.util.concurrent.ConcurrentHashMap.put(Object, Object) line: 1021
    jdk.internal.util.ReferencedKeyMap.put(Object, Object) line: 221
    java.lang.invoke.StringConcatFactory$InlineHiddenClassStrategy.generate(MethodHandles$Lookup, MethodType, String[]) line: 918
    java.lang.invoke.StringConcatFactory.makeConcatWithConstants(MethodHandles$Lookup, String, MethodType, String, Object[]) line: 391
    ...
  ]
}
```

### duration

```text

  duration = 0,00692 ms
  blockingOperation = "Contended monitor enter"
```

Закрепление `0,00692` мс. Запись в `PaymentLedger` ждёт 100 мс. Если бы **pinning** шёл из `Slow.call`, здесь было бы около `100 ms`. Это снова короткая разовая работа JVM, не `synchronized (account)`.

### Что в коде запустило pinning

В `pay` логика списания верная. **Pinning** дала не `synchronized (account)`, а строка 35 в `PaymentLedger.record`:

```text

        records.add(iban + ": -" + amount);
```

Оператор `+` для строк компилятор не склеивает сам. Он ставит вызов `StringConcatFactory.makeConcatWithConstants`. Это та же строка, что в консоли:

```text

    java.lang.invoke.StringConcatFactory$InlineHiddenClassStrategy.generate(...) line: 918
    java.lang.invoke.StringConcatFactory.makeConcatWithConstants(...) line: 391
```

Первый раз, когда программа выполняет именно эту склейку, JVM ещё не знает, как её считать. Поэтому она **генерирует скрытый класс** (`InlineHiddenClassStrategy.generate`) и кладёт его в свою внутреннюю `ConcurrentHashMap`. Это не `byIban` из `PaymentLedger`. Это таблица фабрики склейки внутри JDK.

Пока JVM генерирует этот класс, на **call stack** виртуального потока `pay-11` лежит кадр native или кадр стека JVM. Виртуальный поток в этот момент не может сделать **unmount**: **carrier** остаётся занят. Об этом говорит поле:

```text

  pinnedReason = "Native or VM frame on stack"
```

Двести виртуальных потоков впервые дошли до `iban + ": -" + amount` сразу. Один поток пишет сгенерированный класс в `ConcurrentHashMap`. Остальные ждут **монитор** этой таблицы. Вершина стека — ожидание, не генерация:

```text

  blockingOperation = "Contended monitor enter"
    java.util.concurrent.ConcurrentHashMap.putVal(Object, Object, boolean) line: 1046
```

Поэтому в одном событии два факта: кадр native/JVM не дал снять поток с **carrier**, и поток ещё ждал чужой `putVal`.

`Class.forName(Slow.class.getName())` вызывает загрузку `Slow` и не выполняет `iban + ": -" + amount`. Склейка осталась холодной. Тест с этой строкой всё равно записал **pinning**.

Как разбирать такой блок в следующий раз:

1. `duration` — если доли миллисекунды, это не `Slow.call` на 100 мс.
2. `pinnedReason` — `"Native or VM frame on stack"` значит: в стеке ищите `generate`, `defineClass`, `makeConcat`, `loadClass`. Это работа JVM, не ваш `synchronized`.
3. Первая строка стека — что поток делает сейчас. Здесь `putVal`: ждёт таблицу.
4. Строки `StringConcatFactory` — какую работу JVM запустила. Это склейка `+`.
5. Ниже в полном стеке будет `PaymentLedger.record`. Это ваша строка с `+`. Её меняют на `StringBuilder.append`.

---

## Как исправить

Прогрев теста не используют. Склейку `+` убирают в `PaymentLedger.record`, откуда она попала на виртуальный поток `pay-11`.

### 1. Найти строку в коде

Консоль:

```text

    java.lang.invoke.StringConcatFactory.makeConcatWithConstants(...) line: 391
```

Это оператор `+` на строке 35 `PaymentLedger.record`:

```text

        records.add(iban + ": -" + amount);
```

### 2. Заменить `+` на `StringBuilder`

Файл: `virtual-threads-study/src/main/java/com/example/vtcourse/t03/payments/ledger/PaymentLedger.java`.

```text

        StringBuilder line = new StringBuilder();
        line.append(iban);
        line.append(": -");
        line.append(amount);
        records.add(line.toString());
```

`append` — обычные Java-методы. `StringConcatFactory` скрытый класс не генерирует. На стеке нет кадра native / кадра стека JVM из фабрики склейки. `StringBuffer` не нужен: буфер локальный, чужие потоки его не делят.

`T03PaymentService.pay` не меняют.

### 3. Запустить только `manyAccounts`

```bash

cd /d/Project_infra/greeting-service-infra/virtual-threads-study
./gradlew test --tests "com.example.vtcourse.t03.payments.T03PayTest.manyAccounts"
```

### 4. Что должно быть после исправления

Тест зелёный. В консоли нет блока с `StringConcatFactory` и нет `pinnedReason = "Native or VM frame on stack"` от склейки.

```text

        assertThat(pinned).as("событий jdk.VirtualThreadPinned").isEmpty();
```

### 5. Что дальше

Дальше — [задача 2](03-locks-pinning-tasks.md#задача-2-тарифы-без-static-блока).

---

## Чем это не является

Ниже — как отличить этот случай от настоящей ошибки в `pay`. Ориентир — те же строки консоли:

```text

  duration = 0.204 ms
  blockingOperation = "Contended monitor enter"
    jdk.internal.loader.BuiltinClassLoader.loadClassOrNull(String, boolean) line: 590
```

| Признак | Эта запись | Была бы ошибка в `pay` |
|---|---|---|
| `duration` | доли миллисекунды | около 100 мс, как запись в `PaymentLedger` |
| вершина `stackTrace` | `BuiltinClassLoader.loadClassOrNull` | `Thread.sleep` внутри `Slow.call` или кадр `pay` |
| `blockingOperation` | вход в **монитор** **ClassLoader** | ожидание внутри записи в базу |
| повторяется ли | только пока класс `Slow` ещё не загружен | на каждом платеже |

`synchronized (account)` в `pay` на JDK 27 **carrier** не закрепляет. Это как раз то, что проверяет задача 1. Короткое событие с `loadClass` эту проверку не опровергает.

---

## Как разбирать следующее такое событие

Один и тот же порядок для любого `jdk.VirtualThreadPinned`:

1. Посмотреть `duration`. Сравнить с ожидаемым ожиданием в коде: 100 мс записи, 300 мс сети, 30 с `static`-блока. Если длительность на порядки меньше, сначала ищите разовую работу JVM, а не логику метода.
2. Прочитать `pinnedReason`. В этой распечатке там `(2)`: **unmount** не вышел. Причину ищите в `stackTrace` того же блока, а не в другом коде.
3. Прочитать `blockingOperation`. В этой консоли `"Contended monitor enter"` стоит рядом с вершиной стека `BuiltinClassLoader.loadClassOrNull`. Имя **монитора** берётся из этой вершины, а не из `synchronized (account)` в `pay`.
4. В `stackTrace` найти первый кадр вашего кода и первый кадр JDK над ним. Если над вашим методом внезапно `loadClass` или `<clinit>`, а в исходнике этого вызова нет, кадр вставила JVM.
5. Решить, ошибка это в решении задачи или холодная загрузка класса. Ошибка в решении повторяется на каждом вызове и даёт `duration` сравнимую с работой под блокировкой.
