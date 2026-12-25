# Тема 03. Практика к дополнению: найти pinning из чужой библиотеки

> **Статус:** практика · **Теория:** [03-locks-pinning-additional.md](03-locks-pinning-additional.md) · **Как сдавать:** выполните шаги и ответьте на вопросы в чате: *«Проверь задание 03.N»*.

Практика идёт на приложении Spring Boot `pinning-lab`. Это сервис отчётов: на каждый запрос HTTP (Hypertext Transfer Protocol) он печатает счёт в формате PDF (Portable Document Format) через стороннюю библиотеку. Вы запускаете сервис с записью **JFR** (`Java Flight Recorder`), нагружаете его и по записи находите, какая библиотека закрепляет виртуальные потоки.

Чем отличаются задачи:

- задача 03.5 — библиотека на чистой Java: **pinning** нет, это эталон для сравнения;
- задача 03.6 — C-код библиотеки вызывает Java callback, который ждёт: событие `jdk.VirtualThreadPinned` есть;
- задача 03.7 — C-код библиотеки ждёт сам: события `jdk.VirtualThreadPinned` нет, а **carrier** всё равно занят;
- задача 03.8 — вы пишете код, который убирает **pinning**, и проверяете результат той же записью **JFR** (`Java Flight Recorder`);
- задача 03.9 — вы по записи **JFR** (`Java Flight Recorder`) проверяете, что при **pinning** планировщик не добавляет **carrier**, а при записи файла в режиме `"rws"` добавляет.

---

## Оглавление

- [Как устроен pinning-lab](#как-устроен-pinning-lab)
- [Запуск](#запуск)
- [Порт 8091 уже занят](#порт-8091-уже-занят)
- [Как посмотреть запись JFR текущего задания](#как-посмотреть-запись-jfr-текущего-задания)
- [Задача 03.5. Эталон: библиотека на Java](#задача-035-эталон-библиотека-на-java)
- [Задача 03.6. C-код вызывает Java callback](#задача-036-c-код-вызывает-java-callback)
- [Задача 03.7. C-код ждёт сам, и JFR молчит](#задача-037-c-код-ждёт-сам-и-jfr-молчит)
- [Задача 03.8. Убрать pinning отдельным thread pool](#задача-038-убрать-pinning-отдельным-thread-pool)
- [Задача 03.9. Добавит ли планировщик carrier](#задача-039-добавит-ли-планировщик-carrier)

---

## Как устроен pinning-lab

Модуль лежит в `virtual-threads-study/pinning-lab`. Главный класс — `com.example.pinninglab.PinningLabApplication`.

| Пакет | Что лежит | Менять? |
|---|---|---|
| `thirdparty.pdf` | имитация чужой библиотеки PDF: интерфейс `PdfEngine` и четыре реализации | нет |
| `report` | `ReportController`, `PdfEngines`, `IsolatedPdfService` | только `IsolatedPdfService` в задаче 03.8 |
| `lab` | `LoadController` — нагрузка, замер задержки `/ping` и счётчик **carrier** | нет |

Четыре варианта библиотеки. Каждый печатает PDF примерно за 200 мс:

| Имя в URL | Класс | Что внутри |
|---|---|---|
| `java` | `JavaPdfEngine` | Java-код ждёт диск через `Thread.sleep` |
| `native-callback` | `NativeCallbackPdfEngine` | C-функция `qsort` вызывает Java-метод сравнения, а он ждёт диск |
| `native-blocking` | `NativeBlockingPdfEngine` | C-функция `Sleep` (Windows) или `usleep` (Linux) сама блокирует поток |
| `sync-write` | `SyncWritePdfEngine` | Java-код пишет PDF в файл, открытый в режиме `"rws"`: каждый `write` ждёт диск |

C-код настоящий. Библиотека вызывает функции из системной библиотеки C через Foreign Function and Memory API, поэтому на стеке появляется настоящий **native frame**.

> **Foreign Function and Memory API** — программный интерфейс JDK (`java.lang.foreign`) для вызова функций C из `.dll` или `.so` без Java Native Interface. Для JVM такой вызов — **native frame**, как и вызов метода `native`.

Endpoint сервиса:

| Endpoint | Что делает |
|---|---|
| `GET /reports/{engine}/{orderId}` | печатает PDF в виртуальном потоке запроса |
| `GET /reports/isolated/{engine}/{orderId}` | печатает PDF через `IsolatedPdfService` (задача 03.8) |
| `GET /ping` | отвечает сразу; по задержке видно, свободны ли **carrier** |
| `GET /lab/load/{engine}?requests=20` | 20 одновременных запросов на печать и 10 запросов `/ping` во время печати |
| `GET /lab/load/{engine}?requests=20&mode=isolated` | то же, но через `/reports/isolated/...` |
| `GET /lab/carriers` | сколько **carrier** у планировщика сейчас и их имена `ForkJoinPool-1-worker-N` |

Ответ `/lab/load` — JSON:

- `totalMillis` — за сколько миллисекунд ответили все запросы на печать;
- `pingMaxMillis` и `pingAvgMillis` — самая долгая и средняя задержка `/ping`, пока шла печать;
- `failed` — сколько запросов вернули не HTTP 200;
- `carriersBefore` — сколько **carrier** было перед нагрузкой;
- `carriersMax` — наибольшее число **carrier**, пока шла печать. Отдельный платформенный поток проверяет число раз в 10 мс.

**Почему два carrier.** В `build.gradle` задано `-Djdk.virtualThreadScheduler.parallelism=2`. По умолчанию **carrier** столько, сколько ядер процессора, и на машине с 16 ядрами 20 закреплённых запросов почти незаметны. С двумя **carrier** закрепление видно сразу: `/ping` ждёт, пока освободится хотя бы один **carrier**.

---

## Запуск

1. Запустите приложение с записью **JFR** (`Java Flight Recorder`). Gradle берёт JDK 27 из toolchain. `jfr` и `jcmd` вызывайте полным путём: голый `java` в терминале — это JDK 17.

   ```bash

   cd D:\Project_infra\greeting-service-infra\virtual-threads-study
   .\gradlew.bat :pinning-lab:bootRun -Pjfr
   ```

   Свойство `-Pjfr` добавляет к JVM флаг из `pinning-lab/build.gradle`:

   ```text
   -XX:StartFlightRecording:filename=build/pin.jfr,dumponexit=true,jdk.VirtualThreadPinned#threshold=10ms
   ```

   - `filename=build/pin.jfr` — файл записи при остановке JVM, путь от папки `pinning-lab`;
   - `dumponexit=true` — записать файл при остановке;
   - `jdk.VirtualThreadPinned#threshold=10ms` — писать закрепления дольше 10 мс. При `0ms` в запись попадают десятки закреплений короче миллисекунды: их дают Jackson и `HttpClient`, когда впервые инициализируют свои классы.

   В IntelliJ IDEA запустите `PinningLabApplication` с JRE `C:\Users\sky\.jdks\openjdk-27.0.1.1` и в **VM options** укажите `--enable-native-access=ALL-UNNAMED -Djdk.virtualThreadScheduler.parallelism=2` и флаг **JFR** (`Java Flight Recorder`).

Если Spring пишет `Web server failed to start. Port 8091 was already in use`, сначала остановите старый процесс. Шаги — в [Порт 8091 уже занят](#порт-8091-уже-занят).

2. Дождитесь строки `Started PinningLabApplication` и проверьте сервис:

   ```bash

   curl.exe http://127.0.0.1:8091/ping
   ```

3. Узнайте номер процесса приложения: он нужен для `jcmd`.

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jcmd | findstr PinningLabApplication
   ```

4. Выгрузить запись **JFR** (`Java Flight Recorder`) можно, не останавливая приложение. Команда выполняется из папки `pinning-lab`:

   ```bash

   cd D:\Project_infra\greeting-service-infra\virtual-threads-study\pinning-lab
   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jcmd <pid> JFR.dump name=1 filename=D:\Project_infra\greeting-service-infra\virtual-threads-study\pinning-lab\build\now.jfr
   ```

   `name=1` — имя записи: JVM даёт записи из флага `-XX:StartFlightRecording` номер 1.

---

## Порт 8091 уже занят

Spring пишет `Web server failed to start. Port 8091 was already in use`, когда порт держит прошлый процесс `PinningLabApplication`: предыдущий `bootRun` или запуск из IntelliJ. Новый процесс не стартует, пока старый жив.

Команды — для Git Bash. Путь начинается с `/d/`, это не WSL.

1. Найдите pid:

   ```bash

   "/c/Users/sky/.jdks/openjdk-27.0.1.1/bin/jcmd"
   ```

   В списке строка вида `3784 com.example.pinninglab.PinningLabApplication`. Число слева — pid. Подставьте своё число вместо `3784`.

2. Остановите процесс:

   ```bash

   taskkill //F //PID 3784
   ```

   Два слэша нужны в Git Bash: так Windows получает флаги `/F` и `/PID`.

3. Снова запустите приложение:

   ```bash

   cd /d/Project_infra/greeting-service-infra/virtual-threads-study
   ./gradlew.bat :pinning-lab:bootRun -Pjfr
   ```

Если `jcmd` строки `PinningLabApplication` не показывает, порт занял другой процесс. Его pid — последнее число в строке `LISTENING`:

```bash

netstat -ano | grep 8091
```

Это число тоже подставьте в `taskkill //F //PID`.

---

## Как посмотреть запись JFR текущего задания

У задач 03.5–03.9 нет JUnit. Журнал **JFR** (`Java Flight Recorder`) включает флаг `-Pjfr` при старте приложения. Это другой файл, не `virtual-threads-study/build/pinned-events.jfr` из задач 1–4.

**Где лежит запись этого прогона.** После шага 4 раздела «Запуск» файл: `D:\Project_infra\greeting-service-infra\virtual-threads-study\pinning-lab\build\now.jfr`. Команды `jfr` в шагах задачи вызывайте из папки `pinning-lab`. Следующий `JFR.dump` перезаписывает `now.jfr`. Поэтому сначала нагрузка текущего задания, сразу затем dump, сразу затем `jfr view` или `jfr print`.

**Как смотреть.**

1. Запустите нагрузку `curl` из раздела задания.
2. Выгрузите запись (шаг 4 раздела «Запуск»).
3. Команда печати для этого задания повторена в его шагах: для 03.5, 03.6 и 03.8 — `jfr view pinned-threads`; для 03.6 ещё `jfr print` событий `jdk.VirtualThreadPinned`; для 03.7 — сводка, затем `jdk.NativeMethodSample`; для 03.9 — события `jdk.ThreadStart`.

Если `jfr view pinned-threads` ничего не печатает про пакет `com.example.pinninglab.thirdparty.pdf`, закреплений этой библиотеки в записи нет.

---

## Задача 03.5. Эталон: библиотека на Java

**Раздел теории:** 1, библиотека A.

**Ситуация:**

Сервис печатает счета библиотекой, написанной целиком на Java. Пока библиотека читает шрифт с диска, виртуальный поток делает **unmount**, и **carrier** обслуживает другие запросы. Эта задача даёт цифры, с которыми вы сравните следующие задачи.

**Что сделать:**

1. Запустите нагрузку:

   ```bash

   curl.exe "http://127.0.0.1:8091/lab/load/java?requests=20"
   ```

2. Выгрузите запись в `build/now.jfr` (шаг 4 раздела «Запуск») и посмотрите сводку закреплений:

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr view pinned-threads build/now.jfr
   ```

**Ожидаемый результат:**

| Что смотреть | Результат |
|---|---|
| `totalMillis` | около 200–400 мс: 20 запросов ждут параллельно |
| `pingMaxMillis` | десятки миллисекунд |
| `jfr view pinned-threads` | нет строк с пакетом `com.example.pinninglab.thirdparty.pdf` |

**Как посмотреть запись этого задания.** После `curl` на `/lab/load/java` выгрузите `pinning-lab/build/now.jfr` (шаг 4 раздела «Запуск») и выполните команду `jfr view` из шага 2 этой задачи. Общие шаги — в [Как посмотреть запись JFR текущего задания](#как-посмотреть-запись-jfr-текущего-задания).

**Вопрос для проверки:** почему два **carrier** обслужили 20 запросов, каждый из которых ждёт 200 мс, примерно за 200 мс, а не за `20 × 200 / 2 = 2000` мс?

---

## Задача 03.6. C-код вызывает Java callback

**Раздел теории:** 1, библиотека B; 4, шаги проверки.

**Ситуация:**

Сервис перешёл на другую библиотеку PDF. Её движок написан на C. Во время раскладки страниц C-код вызывает Java-метод библиотеки, и этот метод читает шрифт с диска. Ваш код при этом не изменился: контроллер по-прежнему вызывает `engine.render(orderId)`.

**Что сделать:**

1. Запустите нагрузку:

   ```bash

   curl.exe "http://127.0.0.1:8091/lab/load/native-callback?requests=20"
   ```

2. Сравните `totalMillis` и `pingMaxMillis` с задачей 03.5.
3. Выгрузите запись и посмотрите сводку:

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr view pinned-threads build/now.jfr
   ```
4. Напечатайте события с полным стеком:

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr print --events jdk.VirtualThreadPinned --stack-depth 64 build/now.jfr
   ```

5. В одном событии найдите поля `duration`, `pinnedReason`, `carrierThread` и в `stackTrace` — кадр `ReportController.direct`.

**Ожидаемый результат:**

| Что смотреть | Результат |
|---|---|
| `totalMillis` | около 2000 мс: 20 запросов по 200 мс на двух **carrier** |
| `pingMaxMillis` | больше секунды |
| `jfr view pinned-threads` | строка `NativeCallbackPdfEngine.loadFont()`: самое долгое закрепление около 200 мс, суммарно около 4 с |
| `pinnedReason` | `Native or VM frame on stack` |

**Как посмотреть запись этого задания.** После `curl` на `/lab/load/native-callback` выгрузите `pinning-lab/build/now.jfr` и выполните команды `jfr view` и `jfr print` из шагов 3–4 этой задачи. Общие шаги — в [Как посмотреть запись JFR текущего задания](#как-посмотреть-запись-jfr-текущего-задания).

**Вопросы для проверки:**

1. Метод `loadFont` ждёт обычным `Thread.sleep`, как и в `JavaPdfEngine`. Почему здесь виртуальный поток не сделал **unmount**?
2. Какой кадр в `stackTrace` — первый кадр вашего кода, а какой — первый кадр библиотеки?
3. Самого кадра C-функции `qsort` в `stackTrace` нет. По какому полю события видно, что он лежит на стеке?

---

## Задача 03.7. C-код ждёт сам, и JFR молчит

**Раздел теории:** 4.4, когда событие `jdk.VirtualThreadPinned` не появляется.

**Ситуация:**

Третья библиотека PDF ждёт диск прямо в C-коде, системным вызовом. Java-код в это время не выполняется, поэтому виртуальный поток даже не пытается сделать **park**. Событие `jdk.VirtualThreadPinned` JVM пишет только при попытке **park**, поэтому такое закрепление в сводке не появится.

**Что сделать:**

1. Запустите нагрузку и сравните `pingMaxMillis` с задачами 03.5 и 03.6:

   ```bash

   curl.exe "http://127.0.0.1:8091/lab/load/native-blocking?requests=20"
   ```

2. Выгрузите запись и посмотрите сводку. Есть ли строка с `NativeBlockingPdfEngine`?

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr view pinned-threads build/now.jfr
   ```
3. Найдите библиотеку по сэмплам native-методов. Событие `jdk.NativeMethodSample` **JFR** (`Java Flight Recorder`) пишет по умолчанию раз в 20 мс для каждого потока, который выполняет native-код:

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr print --events jdk.NativeMethodSample --stack-depth 8 build/now.jfr | findstr /C:"virtual)"
   ```

4. Найдите библиотеку по дампу потоков. Во втором терминале запустите нагрузку на 40 запросов и, пока она идёт (около 4 секунд), снимите дамп:

   ```bash

   curl.exe "http://127.0.0.1:8091/lab/load/native-blocking?requests=40"
   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jcmd <pid> Thread.dump_to_file -format=json D:\Project_infra\greeting-service-infra\virtual-threads-study\pinning-lab\build\threads.json
   findstr NativeBlockingPdfEngine D:\Project_infra\greeting-service-infra\virtual-threads-study\pinning-lab\build\threads.json
   ```

**Ожидаемый результат:**

| Что смотреть | Результат |
|---|---|
| `pingMaxMillis` | больше секунды, как в задаче 03.6 |
| `jfr view pinned-threads` | строки с `NativeBlockingPdfEngine` нет |
| `jdk.NativeMethodSample` | `sampledThread = "tomcat-handler-…" (…, virtual)`, верхний кадр `NativeC.sleepInC`, ниже `NativeBlockingPdfEngine.render` |
| дамп потоков | у потока `"virtual": true`, `"state": "RUNNABLE"`, есть поле `"carrier"`, верхний кадр `NativeC.sleepInC` |

**Как посмотреть запись этого задания.** После `curl` на `/lab/load/native-blocking` выгрузите `pinning-lab/build/now.jfr` и выполните команды `jfr view` и `jfr print` из шагов 2–3 этой задачи. Общие шаги — в [Как посмотреть запись JFR текущего задания](#как-посмотреть-запись-jfr-текущего-задания).

**Вопросы для проверки:**

1. Почему `/ping` ждёт так же долго, как в задаче 03.6, а событий `jdk.VirtualThreadPinned` нет?
2. Какие два признака в дампе потоков показывают, что виртуальный поток держит **carrier**, а не ждёт отмонтированным?
3. Если сервис медленный, процессор свободен, а сводка закреплений пустая, какие две проверки вы сделаете следующими?

---

## Задача 03.8. Убрать pinning отдельным thread pool

**Раздел теории:** 2 и 5.

**Ситуация:**

Заменить библиотеку PDF нельзя. Нужно вызывать её так, чтобы её C-код не держал **carrier** виртуальных потоков. Тогда `/ping` и остальные запросы сервиса отвечают быстро, даже пока идёт печать.

**Что сделать:**

Допишите метод `render(String engineName, String orderId)` в `report/IsolatedPdfService`.

1. Библиотеку вызывает не виртуальный поток запроса, а поток из отдельного **thread pool** платформенных потоков. Например, `Executors.newFixedThreadPool(8)`.
2. Виртуальный поток запроса ждёт результат обычным Java-методом, например `Future.get()`.
3. **Thread pool** создаётся один раз на весь сервис, а не на каждый запрос.
4. При остановке `ApplicationContext` **thread pool** закрывается.
5. Если библиотека бросила исключение, оно доходит до контроллера.

До решения `GET /reports/isolated/...` отвечает HTTP 501 с номером задачи.

**Проверка:**

1. Перезапустите приложение с `-Pjfr`.
2. Запустите нагрузку на обе native-библиотеки в режиме `isolated`:

   ```bash

   curl.exe "http://127.0.0.1:8091/lab/load/native-callback?requests=20&mode=isolated"
   curl.exe "http://127.0.0.1:8091/lab/load/native-blocking?requests=20&mode=isolated"
   ```

3. Выгрузите запись и посмотрите сводку:

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr view pinned-threads build/now.jfr
   ```

**Ожидаемый результат:**

| Что смотреть | Результат |
|---|---|
| `failed` | 0 |
| `pingMaxMillis` | десятки миллисекунд, как в задаче 03.5 |
| `totalMillis` | около 600 мс: 20 запросов на 8 платформенных потоках, `⌈20 / 8⌉ × 200 мс` |
| `jfr view pinned-threads` | нет строки `NativeCallbackPdfEngine.loadFont()` |

**Как посмотреть запись этого задания.** После обоих `curl` с `mode=isolated` выгрузите `pinning-lab/build/now.jfr` и выполните команду `jfr view` из шага 3 этой задачи. Общие шаги — в [Как посмотреть запись JFR текущего задания](#как-посмотреть-запись-jfr-текущего-задания).

**Вопросы для проверки:**

1. Почему `loadFont` в режиме `isolated` больше не даёт `jdk.VirtualThreadPinned`, хотя C-код и `Thread.sleep` остались прежними?
2. От чего зависит размер **thread pool** и что будет с `totalMillis`, если поставить `newFixedThreadPool(2)`?

---

## Задача 03.9. Добавит ли планировщик carrier

**Раздел теории:** 4.5, почему планировщик не добавляет **carrier** при **pinning**.

**Ситуация:**

У планировщика два **carrier**, а предел `jdk.virtualThreadScheduler.maxPoolSize` — 256. В задаче 03.7 C-код библиотеки `native-blocking` занял оба **carrier**, и `/ping` ждал больше секунды. Возникает вопрос: почему планировщик не запустил третий **carrier**, хотя до предела далеко?

Чтобы ответить, вы сравните две библиотеки, которые ждут по 200 мс:

- `native-blocking` ждёт в C-функции `Sleep`;
- `sync-write` ждёт в `RandomAccessFile.write`, потому что файл открыт в режиме `"rws"`.

**Что сделать:**

1. Перезапустите приложение с `-Pjfr`. Запасные **carrier** от прошлых задач живут около 30 секунд, и после перезапуска они не мешают.
2. Посмотрите, сколько **carrier** у планировщика до нагрузки:

   ```bash

   curl http://127.0.0.1:8091/lab/carriers
   ```

3. Запустите нагрузку на `native-blocking` и сразу после неё снова посмотрите `/lab/carriers`:

   ```bash

   curl.exe "http://127.0.0.1:8091/lab/load/native-blocking?requests=20"
   curl http://127.0.0.1:8091/lab/carriers
   ```

4. Запустите нагрузку на `sync-write` и снова посмотрите `/lab/carriers`:

   ```bash

   curl.exe "http://127.0.0.1:8091/lab/load/sync-write?requests=20"
   curl http://127.0.0.1:8091/lab/carriers
   ```

5. Выгрузите запись **JFR** (`Java Flight Recorder`) (шаг 4 раздела «Запуск») и найдите запуски новых **carrier**:

   ```bash

   C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr print --events jdk.ThreadStart --stack-depth 20 build/now.jfr > build/thread-start.txt
   findstr /C:"thread = \"ForkJoinPool-1-worker-" build\thread-start.txt
   findstr /C:"SyncWritePdfEngine.render" build\thread-start.txt
   findstr /C:"NativeBlockingPdfEngine.render" build\thread-start.txt
   ```

6. Откройте `build/thread-start.txt` и найдите событие для `ForkJoinPool-1-worker-4`. Прочитайте его `stackTrace` снизу вверх: ваш код, библиотека, метод JDK, `ForkJoinPool`.
7. Найдите событие для `ForkJoinPool-1-worker-3`. Определите по `stackTrace`, какой код запустил этот **carrier**.

**Ожидаемый результат:**

| Что смотреть | `native-blocking` | `sync-write` |
|---|---|---|
| `carriersBefore` → `carriersMax` | 3 → 3 | 3 → около 22 |
| `pingMaxMillis` | больше секунды | десятки миллисекунд |
| `totalMillis` | около 2000 мс | около 300 мс |
| событий `jdk.ThreadStart` с этой библиотекой в стеке | 0 | около 19 |

Первая команда `findstr` из шага 5 показывает все запуски **carrier** за время записи: около 22 строк. Из них 2 **carrier** запущены при старте, 1 — при первой записи лога, остальные — при нагрузке `sync-write`.

Пример события из шага 6:

```text
jdk.ThreadStart {
  thread = "ForkJoinPool-1-worker-4"
  parentThread = "ForkJoinPool-1-worker-1"
  stackTrace = [
    java.lang.System$1.start(Thread, ThreadContainer) line: 2241
    jdk.internal.vm.SharedThreadContainer.start(Thread) line: 147
    java.util.concurrent.ForkJoinPool.createWorker() line: 1754
    java.util.concurrent.ForkJoinPool.tryCompensate(long) line: 2216
    java.util.concurrent.ForkJoinPool.beginCompensatedBlock() line: 4349
    ...
    jdk.internal.misc.CarrierThread.beginBlocking() line: 77
    jdk.internal.misc.Blocker.begin() line: 70
    jdk.internal.misc.Blocker.begin(boolean) line: 81
    java.io.RandomAccessFile.implWriteBytes(byte[], int, int) line: 600
    ...
    java.io.RandomAccessFile.write(byte[]) line: 629
    com.example.pinninglab.thirdparty.pdf.SyncWritePdfEngine.writePages(Path) line: 53
    com.example.pinninglab.thirdparty.pdf.SyncWritePdfEngine.render(String) line: 34
    com.example.pinninglab.report.ReportController.direct(String, String) line: 44
    ...
  ]
}
```

Числа сняты на JDK 27.0.1.1 под Windows. Если первым запросом после старта был не `/lab/carriers`, а сразу нагрузка, `carriersBefore` может быть 2: третий **carrier** появляется, когда logback впервые пишет строку лога.

**Как посмотреть запись этого задания.** После нагрузок `native-blocking` и `sync-write` выгрузите `pinning-lab/build/now.jfr` и выполните команды `jfr print` / `findstr` из шага 5 этой задачи. Общие шаги — в [Как посмотреть запись JFR текущего задания](#как-посмотреть-запись-jfr-текущего-задания).

**Вопросы для проверки:**

1. Какой метод JDK в стеке события `ForkJoinPool-1-worker-4` попросил у `ForkJoinPool` запасной поток?
2. Почему на `native-blocking` такого метода в стеке нет, и поэтому планировщик не запускает новый **carrier**?
3. Какой код запустил `ForkJoinPool-1-worker-3` ещё до нагрузки `sync-write`?
4. `sync-write` тоже держит поток операционной системы 200 мс на каждый запрос. Почему `/ping` при этом отвечает за десятки миллисекунд?
5. Можно ли исправить `native-blocking`, подняв `jdk.virtualThreadScheduler.maxPoolSize` до 1000? Объясните по результату этой задачи.
