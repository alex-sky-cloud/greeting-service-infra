# Практические задания

Задания идут по возрастанию сложности и опираются на код проекта. Для каждого есть приёмочный тест в
`src/test/java/ru/interview/loom/TasksAcceptanceTest.java` под `@Disabled("Задание N")`.

Как сдавать задание:

1. Сделать задание (места отмечены `// TODO Задание N`).
2. Снять `@Disabled` с теста задания.
3. Запустить `./gradlew test --tests '*TasksAcceptanceTest*'` — тест должен стать зелёным.
4. Проверить, что остальные тесты не сломались: `./gradlew build`.

Правила кода: осмысленные имена, diamond без типа справа (`new ArrayList<>()`), `.toList()` вместо
`Collectors.toList()`, JavaDoc на русском над каждым новым методом.

---

## Задание 1. Четвёртый сервис: криптовалюта

**Цель.** Понять, как добавить подзадачу в scope и достать поля из своего `Subtask<T>`.

**Что сделать.**
- Record `CryptoQuote(String symbol, BigDecimal priceUsd)` в `model/`.
- Метод `cryptoQuote(String symbol, ScenarioOptions scenario)` в `ExternalServicesClient`: `GET /stub/crypto/{symbol}`,
  задержка `stub.crypto-delay`, при ошибке — `UpstreamException("crypto", ...)`.
- Параметр `crypto` у `GET /api/report`. Если он задан — четвёртый `fork()` в `StructuredReportService`.
- Поле `CryptoQuote crypto` в `ClientReport` (`null`, если не запрашивали).

**Файлы.** `model/CryptoQuote.java`, `model/ClientReport.java`, `client/ExternalServicesClient.java`,
`report/StructuredReportService.java`, `report/ReportAssembler.java`, `report/FutureReportService.java`, `web/ReportController.java`.

**Приёмка.** Тест `task1CryptoIsTheFourthSubtask`.

```bash
curl -s 'http://localhost:8080/api/report?crypto=BTC' | jq '.crypto, .elapsedMs'
# {"symbol": "BTC", "priceUsd": 97000.00} и время по-прежнему ~1800 мс
curl -s -w ' %{http_code}\n' 'http://localhost:8080/api/report?crypto=BTC&fail=crypto'
# {"error":"upstream_failure","service":"crypto",...} 502 — быстрее чем за 1 с
```

**Подсказка.** `Subtask<CryptoQuote> cryptoTask = crypto.isBlank() ? null : scope.fork(...)`; `get()` — только после `join()`.

---

## Задание 2. Частичный ответ: новости необязательны

**Цель.** Отличать обязательные подзадачи от необязательных: сбой необязательной не должен отменять весь scope.

**Что сделать.**
- Если упал любой источник новостей, отчёт приходит со статусом 200, `news: []` и предупреждением в новом поле
  `List<String> warnings` (например `"news: новости reuters: HTTP 503"`).
- Сбой биржи или курса по-прежнему даёт 502. Без сбоев `warnings: []`.

**Файлы.** `report/StructuredReportService.java`, `model/ClientReport.java`, `report/ReportAssembler.java`.

**Приёмка.** Тест `task2PartialReportWhenOptionalServiceFails`.

```bash
curl -s 'http://localhost:8080/api/report?fail=reuters' | jq '.news, .warnings, .elapsedMs'
# [] ["news: новости reuters: HTTP 503"] ~600
```

**Подсказка.** Javadoc `StructuredTaskScope` советует обрабатывать такой случай **внутри подзадачи**: поймать
`UpstreamException` и вернуть результат-заглушку (например record `NewsResult(items, warnings)`).
`InterruptedException` не перехватывать — иначе сломается отмена.

---

## Задание 3. Первый успешный из зеркал курса

**Цель.** Освоить другую политику завершения: `Joiner.anySuccessfulOrThrow()`.

**Что сделать.** Реализовать `MirrorRateService.fastestRate`: опросить все зеркала из `stub.currency-mirrors`
(`mirror-a` 800 мс, `mirror-b` 300 мс, `mirror-c` 500 мс) параллельно и вернуть первый успешный ответ. Остальные запросы
отменить. Если упали все — 502 с `service: "currency"`. Каждый вызов обернуть в `tracker.track("currency:" + имя, ...)`.

**Файлы.** `report/MirrorRateService.java`.

**Приёмка.** Тест `task3FirstSuccessfulMirrorWins`.

```bash
curl -s -w ' %{time_total}\n' 'http://localhost:8080/api/rate?currency=BYN'
# {"currency":"BYN","rate":3.25,"source":"mirror-b"} ~0.3
curl -s 'http://localhost:8080/api/rate?currency=BYN&failMirror=mirror-b'
# ... "source":"mirror-c"
curl -s -w ' %{http_code}\n' 'http://localhost:8080/api/rate?currency=BYN&failMirror=mirror-a,mirror-b,mirror-c'
# {"error":"upstream_failure","service":"currency",...} 502
```

**Подсказка.** `StructuredTaskScope.open(Joiner.<CurrencyRate, UpstreamException>anySuccessfulOrThrow(функция))` —
тогда `join()` сразу возвращает `CurrencyRate` и бросает ваше исключение вместо `ExecutionException`.

---

## Задание 4. Ограничение параллелизма через Semaphore

**Цель.** Понять, чем ограничивать нагрузку на внешний сервис при виртуальных потоках.

**Что сделать.** Биржа выдерживает 2 одновременных запроса (`stub.stock-max-concurrent=2`), лишние получают 429.
Ограничить число одновременных запросов к бирже в `ExternalServicesClient.stockQuote`.

**Файлы.** `client/ExternalServicesClient.java`.

**Приёмка.** Тест `task4SemaphoreProtectsStockExchange`: 8 параллельных `GET /api/report` — все 200.

```bash
seq 8 | xargs -P8 -I{} curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8080/api/report
# восемь строк 200 (без Semaphore часть ответов — 502)
```

**Подсказка.** `java.util.concurrent.Semaphore`, `acquire()` / `release()` в `finally`. Пул потоков для этого
не подходит: виртуальные потоки не пулят, ограничивают ресурс, а не потоки.

---

## Задание 5. Контекст запроса через ScopedValue

**Цель.** Передать данные во все подзадачи без параметров методов и без `ThreadLocal`.

**Что сделать.**
- В `RequestContext` объявить `ScopedValue<String> REQUEST_ID`.
- В `ReportController.report` взять заголовок `X-Request-Id` (если нет — `UUID`) и выполнить сборку отчёта внутри
  `ScopedValue.where(REQUEST_ID, id).call(...)`.
- В `ExternalServicesClient` добавлять заголовок `X-Request-Id` к каждому исходящему запросу, если значение привязано.

**Файлы.** `support/RequestContext.java`, `web/ReportController.java`, `client/ExternalServicesClient.java`.

**Приёмка.** Тест `task5RequestIdReachesEveryUpstreamCall`.

```bash
curl -s -o /dev/null -H 'X-Request-Id: demo-42' http://localhost:8080/api/report
curl -s 'http://localhost:8080/stub/journal?requestId=demo-42' | jq -r '.[].service'
# currency:main, stock, news:reuters, news:bloomberg, news:interfax (в любом порядке)
```

**Подсказка.** Подзадачи `fork()` наследуют привязки `ScopedValue` владельца scope, в том числе во вложенном scope
новостей. Проверьте, что будет в варианте на `Future` (`/api/report-futures`), и объясните почему.

---

## Задание 6. Дедлайн на новости: берём то, что успело

**Цель.** Свой критерий завершения: `Joiner.allUntil(...)` + таймаут вложенного scope.

**Что сделать.** Параметр `newsDeadlineMs` у `GET /api/report`. Если задан, в отчёт попадают только источники,
ответившие за это время, опоздавшие отменяются, а в `warnings` появляется
`"news: interfax не успел за 1300 мс"`. Без параметра поведение прежнее.

**Файлы.** `report/StructuredReportService.java`, `web/ReportController.java` (нужно задание 2).

**Приёмка.** Тест `task6NewsDeadlineKeepsOnlyFastSources`.

```bash
curl -s 'http://localhost:8080/api/report?newsDeadlineMs=1300' | jq '[.news[].source], .warnings, .elapsedMs'
# ["reuters","bloomberg"] ["news: interfax не успел за 1300 мс"] ~1300
```

**Подсказка.** `StructuredTaskScope.open(Joiner.<NewsItem>allUntil(subtask -> false), cf -> cf.withTimeout(...))`.
При таймауте такой joiner не бросает исключение, а возвращает список всех `Subtask`: смотрите `state()`.

---

## Задание 7. Отмена на Future вручную — и сравнение

**Цель.** Увидеть, сколько кода стоит то, что scope делает сам.

**Что сделать.** Параметр `cancelOnFailure=true` у `GET /api/report-futures`: при сбое любой задачи отменить остальные
(`Future.cancel(true)`), чтобы ответ пришёл быстрее 1 с. Без параметра поведение прежнее (~1,8 с).
Письменно (в комментарии к методу) ответить: почему о сбое биржи вариант на `Future` узнаёт только на 300-й мс, а не на
200-й, и как это исправить без structured concurrency.

**Файлы.** `report/FutureReportService.java`, `web/ReportController.java`.

**Приёмка.** Тест `task7FuturesCancelOthersManually`.

```bash
curl -s -w ' %{time_total}\n' 'http://localhost:8080/api/report-futures?fail=stock&cancelOnFailure=true'
# {"error":"upstream_failure","service":"stock",...} ~0.3
```

**Подсказка.** `get()` по очереди ждёт сначала курс. Посмотрите на `ExecutorCompletionService` или
`CompletableFuture.anyOf` — и сравните объём кода со `StructuredTaskScope`.
