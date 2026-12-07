# loom-aggregator

Агрегатор внешних сервисов на **виртуальных потоках** и **structured concurrency** (`StructuredTaskScope`).
Клиент получает один отчёт, собранный из трёх сервисов: курс валют, котировка с биржи и новости из трёх источников.
Сервисы — HTTP-заглушки в этом же приложении (`/stub/**`), агрегатор ходит к ним по сети через `RestClient`.

## Настройка IntelliJ IDEA

Чтобы запустить `LoomAggregatorApplication` из IDE. Сборку делает Gradle, сервер слушает http://localhost:8080.

1. **File | Project Structure | Platform Settings | SDKs** — добавьте JDK 27 (имя, например, `openjdk_27`; папка `C:\Users\sky\.jdks\openjdk-27...`).
   Для чего: IDE должна знать, каким JDK пользоваться в редакторе и в конфигурации запуска. Если при сохранении ошибка «Please specify SDK name» — в списке уже есть SDK с пустым именем: удалите его и сохраните снова.

2. **File | Project Structure | Project Settings | Project** — SDK и Language level. Укажите JDK 27; Language level — «27 Preview», если версия IDEA его показывает.
   Для чего: подсветка и анализ кода в редакторе. IntelliJ IDEA 2024.3 может ещё не знать Java 27 — это не мешает: сборку делает Gradle.

3. **Settings | Build, Execution, Deployment | Build Tools | Gradle** — **Gradle JVM** = 27 и **Build and run using** = Gradle.
   Для чего: демон Gradle и задачи (`build`, `bootRun`, тесты) идут на JDK 27; сборка совпадает с командной строкой, а не с компилятором IDEA.

4. **Run/Debug Configuration** для `LoomAggregatorApplication`:
   - JRE: «java SDK of 'loom-aggregator.main' module»; в поле модуля — `-cp loom-aggregator.main`.
     Для чего: иначе ошибка «module not specified».
   - Modify options > раздел Java > Add VM options: `--enable-preview`.
     Для чего: иначе `UnsupportedClassVersionError: Preview features are not enabled` — классы собраны с preview (`StructuredTaskScope` в Java 27).
   - Modify options > Working directory = папка проекта (каталог с `build.gradle`).
     Для чего: файл ошибок `app.log` пишется в корень проекта, а не в родительскую папку.

5. После строки `Started LoomAggregatorApplication` сервер работает и ждёт запросов на http://localhost:8080 — это не зависание. Остановить — кнопкой Stop.

## Требования

| Что | Версия | Почему |
|---|---|---|
| JDK | **27** (Temurin 27.0.1.1) | последний GA; Spring Boot 4.2 поддерживает Java 17–27 |
| Spring Boot | **4.2.0** | последний GA |
| Gradle | **9.9.3** (wrapper в проекте) | последний стабильный; Java 27 поддерживается с Gradle 9.8 |

- Отдельная зависимость для виртуальных потоков не нужна: они есть в JDK с 21 (JEP 444).
- `StructuredTaskScope` в Java 27 — **preview API** (JEP 533): нужен флаг `--enable-preview`. Он уже прописан в `build.gradle`
  для `compileJava`, `compileTestJava`, `test`, `bootRun` и `javadoc`.
- JDK 27 ставить заранее не обязательно: плагин `foojay-resolver-convention` в `settings.gradle` скачает его сам (toolchain).
  Сам Gradle можно запускать на любой JDK 17–27.

## Запуск

```bash

./gradlew bootRun          # приложение на http://localhost:8080
./gradlew build            # компиляция + все тесты
./gradlew javadoc          # HTML-документация в build/docs/javadoc
```

Готовый jar запускается с тем же флагом: `java --enable-preview -jar build/libs/loom-aggregator-0.0.1-SNAPSHOT.jar`.

## Эндпоинты

| Запрос | Что показывает |
|---|---|
| `GET /api/report` | отчёт на `StructuredTaskScope` |
| `GET /api/report?fail=stock` | сбой биржи: scope отменяет остальные подзадачи |
| `GET /api/report?slow=news` | новости тормозят 6 с, таймаут scope 3 с: ответ 504 |
| `GET /api/report-futures?fail=stock` | то же на `Future` + try-with-resources: ждём ненужные новости |
| `GET /api/report-futures?fail=stock&mode=leak` | `Future` без закрытия executor: новости грузятся после ответа |
| `GET /api/rate` | курс от самого быстрого зеркала — задание 3, пока `501` |
| `GET /stub/currency/{code}`, `/stub/stock/{ticker}`, `/stub/news/{source}`, `/stub/crypto/{symbol}` | заглушки: параметры `delayMs`, `fail` |

Параметры `fail` и `slow` принимают список через запятую: `currency`, `stock`, `news`, `reuters`, `bloomberg`, `interfax`.
Задержки (`application.yaml`): курс 300 мс, биржа 200 мс, новости 600 / 1000 / 1800 мс, общий таймаут `aggregator.timeout=3s`.

## Реальный вывод (запуск 7 декабря 2026, JDK 27.0.1.1)

### 1. Успех: время = самый медленный сервис (~1,8 с), а не сумма (~3,9 с)

```text

$ curl -s -w '\nHTTP %{http_code} за %{time_total} с\n' 'http://localhost:8080/api/report?ticker=AAPL&currency=BYN'
{"ticker":"AAPL","priceUsd":230.10,"currency":"BYN","rate":3.25,"priceInCurrency":747.83,"news":[{"source":"reuters","headline":"AAPL: выручка выше прогноза"},{"source":"bloomberg","headline":"AAPL: аналитики повысили целевую цену"},{"source":"interfax","headline":"AAPL: объём торгов вырос"}],"mode":"structured","elapsedMs":1807,"handlerThread":"tomcat-handler-7 virtual=true carrier=ForkJoinPool-1-worker-4","handlerVirtual":true}
HTTP 200 за 1.810869 с
```

`handlerVirtual: true` — Tomcat обработал запрос в виртуальном потоке (`spring.threads.virtual.enabled=true`).

### 2. Сбой биржи: ответ через ~0,2 с, остальные подзадачи отменены

```text
$ curl -s -w '\nHTTP %{http_code} за %{time_total} с\n' 'http://localhost:8080/api/report?fail=stock'
{"error":"upstream_failure","service":"stock","message":"биржа: HTTP 503","elapsedMs":231}
HTTP 502 за 0.235772 с
```

Лог приложения (сокращён):

```text
12:30:33.594 [+    0 мс] [tomcat-handler-14 virtual=true carrier=ForkJoinPool-1-worker-4] GET /api/report ticker=AAPL fail=stock slow=
12:30:33.595 [+    0 мс] [tomcat-handler-14 virtual=true carrier=ForkJoinPool-1-worker-4] scope: открываю, таймаут 3000 мс
12:30:33.595 [+    0 мс] [tomcat-handler-14 virtual=true carrier=ForkJoinPool-1-worker-4] scope: 3 подзадачи запущены, владелец ждёт в join()
12:30:33.595 [+    0 мс] [report-7 virtual=true carrier=ForkJoinPool-1-worker-5] stock: старт
12:30:33.595 [+    0 мс] [report-8 virtual=true carrier=ForkJoinPool-1-worker-7] news: старт
12:30:33.595 [+    0 мс] [report-6 virtual=true carrier=ForkJoinPool-1-worker-8] currency: старт
12:30:33.596 [+    0 мс] [news-7 virtual=true carrier=ForkJoinPool-1-worker-8] news:bloomberg: старт
12:30:33.596 [+    0 мс] [news-6 virtual=true carrier=ForkJoinPool-1-worker-3] news:reuters: старт
12:30:33.596 [+    0 мс] [news-8 virtual=true carrier=ForkJoinPool-1-worker-2] news:interfax: старт
12:30:33.799 [+  200 мс] [tomcat-handler-16 virtual=true carrier=ForkJoinPool-1-worker-5] stub stock: отвечаю 503
12:30:33.819 [+  224 мс] [report-7 virtual=true carrier=ForkJoinPool-1-worker-5] stock: сбой -> биржа: HTTP 503
12:30:33.823 [+  228 мс] [report-6 virtual=true carrier=ForkJoinPool-1-worker-1] currency: отменён (interrupt)
12:30:33.824 [+  228 мс] [news-7 virtual=true carrier=ForkJoinPool-1-worker-7] news:bloomberg: отменён (interrupt)
12:30:33.823 [+  228 мс] [news-8 virtual=true carrier=ForkJoinPool-1-worker-4] news:interfax: отменён (interrupt)
12:30:33.823 [+  228 мс] [news-6 virtual=true carrier=ForkJoinPool-1-worker-5] news:reuters: отменён (interrupt)
12:30:33.824 [+  228 мс] [report-8 virtual=true carrier=ForkJoinPool-1-worker-5] news: отменён (interrupt)
12:30:33.824 [+  229 мс] [tomcat-handler-14 virtual=true carrier=ForkJoinPool-1-worker-5] scope: закрыт с ошибкой -> ru.interview.loom.client.UpstreamException: биржа: HTTP 503
12:30:33.899 [+  300 мс] [tomcat-handler-15 virtual=true carrier=ForkJoinPool-1-worker-5] stub currency:main: отвечаю 200
12:30:34.199 [+  600 мс] [tomcat-handler-18 virtual=true carrier=ForkJoinPool-1-worker-3] stub news:reuters: отвечаю 200
12:30:34.599 [+ 1000 мс] [tomcat-handler-19 virtual=true carrier=ForkJoinPool-1-worker-3] stub news:bloomberg: отвечаю 200
12:30:35.399 [+ 1800 мс] [tomcat-handler-17 virtual=true carrier=ForkJoinPool-1-worker-3] stub news:interfax: отвечаю 200
```

- Подзадачи работают в виртуальных потоках `report-N` / `news-N`; носитель (`carrier`) — поток `ForkJoinPool`, он может смениться после блокировки.
- После сбоя биржи scope прерывает (`interrupt`) курс и все источники новостей, `close()` дожидается их, и ответ уходит на 229-й мс.
- Заглушки дорабатывают свои `sleep` — это «чужой сервер», отмена освобождает только наши потоки и соединения.

### 3. Таймаут scope

```text
$ curl -s -w '\nHTTP %{http_code} за %{time_total} с\n' 'http://localhost:8080/api/report?slow=news'
{"error":"timeout","service":null,"message":"отчёт не собран за 3000 мс","elapsedMs":3003}
HTTP 504 за 3.006439 с
```

### 4. Тот же сбой на `Future` (executor в try-with-resources): ответ только через ~1,8 с

```text
$ curl -s -w '\nHTTP %{http_code} за %{time_total} с\n' 'http://localhost:8080/api/report-futures?fail=stock'
{"error":"upstream_failure","service":"stock","message":"биржа: HTTP 503","elapsedMs":1808}
HTTP 502 за 1.813666 с
```

```text
12:30:42.574 [+  209 мс] [future-1 virtual=true carrier=ForkJoinPool-1-worker-3] stock: сбой -> биржа: HTTP 503
12:30:42.672 [+  307 мс] [future-0 virtual=true carrier=ForkJoinPool-1-worker-4] currency: готово -> CurrencyRate[currency=BYN, rate=3.25, source=main]
12:30:42.672 [+  307 мс] [tomcat-handler-27 virtual=true carrier=ForkJoinPool-1-worker-4] futures-wait: сбой -> биржа: HTTP 503; остальные задачи продолжают работать
12:30:42.971 [+  607 мс] [future-2 virtual=true carrier=ForkJoinPool-1-worker-2] news:reuters: готово -> NewsItem[source=reuters, headline=AAPL: выручка выше прогноза]
12:30:43.371 [+ 1006 мс] [future-3 virtual=true carrier=ForkJoinPool-1-worker-3] news:bloomberg: готово -> NewsItem[source=bloomberg, headline=AAPL: аналитики повысили целевую цену]
12:30:44.171 [+ 1807 мс] [future-4 virtual=true carrier=ForkJoinPool-1-worker-4] news:interfax: готово -> NewsItem[source=interfax, headline=AAPL: объём торгов вырос]
12:30:44.172 [+ 1807 мс] [tomcat-handler-27 virtual=true carrier=ForkJoinPool-1-worker-4] executor: закрыт, все задачи завершены
```

### 5. `Future` без закрытия executor: ответ быстрый, но работа «утекает»

```text
$ curl -s -w '\nHTTP %{http_code} за %{time_total} с\n' 'http://localhost:8080/api/report-futures?fail=stock&mode=leak'
{"error":"upstream_failure","service":"stock","message":"биржа: HTTP 503","elapsedMs":307}
HTTP 502 за 0.310641 с
```

В логе после ответа (на 306-й мс) ещё 1,5 с идут строки `news:...: готово` — результат уже никому не нужен.

### 6. Задание 3 ещё не сделано

```text
$ curl -s -w '\nHTTP %{http_code} за %{time_total} с\n' 'http://localhost:8080/api/rate?currency=BYN'
{"error":"not_implemented","service":null,"message":"Задание 3: не реализовано","elapsedMs":1}
HTTP 501 за 0.005146 с
```

## Структура

```text
src/main/java/ru/interview/loom/
├── LoomAggregatorApplication.java
├── config/   AggregatorProperties, StubProperties     — настройки (таймаут, задержки заглушек)
├── model/    CurrencyRate, StockQuote, NewsItem, ClientReport, ErrorResponse — record-типы
├── client/   ExternalServicesClient (RestClient), UpstreamException
├── stub/     StubController, StubJournal              — HTTP-заглушки внешних сервисов
├── report/   StructuredReportService                  — StructuredTaskScope, вложенный scope для новостей
│             FutureReportService                      — тот же отчёт на Future (wait / leak)
│             MirrorRateService                        — заготовка задания 3
│             SubtaskTracker, ReportAssembler, ReportTimeoutException
├── support/  ThreadLog, RequestClock, ScenarioOptions, SubtaskStats, RequestContext
└── web/      ReportController, ApiExceptionHandler    — 502 / 504 / 501
src/test/java/ru/interview/loom/
├── ReportScenariosTest   — успех, сбой с отменой, таймаут, Future wait / leak
├── ScenarioOptionsTest
└── TasksAcceptanceTest   — приёмка заданий, каждый тест под @Disabled("Задание N")
```

## Практические задания

См. [TASKS.md](TASKS.md): 7 заданий по возрастанию сложности. Сделали задание — снимите `@Disabled` с его теста
в `TasksAcceptanceTest` и запустите `./gradlew test --tests '*TasksAcceptanceTest*'`.

## Источники

- JEP 444 Virtual Threads (Java 21): https://openjdk.org/jeps/444
- JEP 491 Synchronize Virtual Threads without Pinning (Java 24): https://openjdk.org/jeps/491
- JEP 506 Scoped Values (Java 25): https://openjdk.org/jeps/506
- JEP 533 Structured Concurrency, Seventh Preview (Java 27): https://openjdk.org/jeps/533
- Javadoc `StructuredTaskScope` (Java 27): https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/StructuredTaskScope.html
- Spring Boot, virtual threads: https://docs.spring.io/spring-boot/reference/features/spring-application.html#features.spring-application.virtual-threads
- Spring Boot system requirements: https://docs.spring.io/spring-boot/system-requirements.html
- Gradle compatibility matrix: https://docs.gradle.org/current/userguide/compatibility.html
