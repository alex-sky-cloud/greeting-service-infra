# Дополнение к теме 03: native frame внутри чужой библиотеки

> **К теме:** [03-locks-pinning.md](03-locks-pinning.md), раздел «В каких случаях ещё возможен pinning» · **Практика:** [03-locks-pinning-additional-tasks.md](03-locks-pinning-additional-tasks.md)

Документ отвечает на практический вопрос. Вы сами не пишете метод с модификатором `native`, а только вызываете библиотеку, например для печати PDF. Внутри библиотеки может быть C-код. Влияет ли это на ваш виртуальный поток, насколько это частая проблема и как её найти.

Короткий ответ:

- **native frame** из библиотеки попадает на стек вашего виртуального потока;
- вред появляется только тогда, когда C-код внутри этого вызова долго ждёт;
- замену закреплённому **carrier** планировщик не запускает: в записи **JFR** (`Java Flight Recorder`) нет событий `jdk.ThreadStart` для новых `ForkJoinPool-1-worker-N` (раздел 4.5);
- в обычном Spring-сервисе это редкость, а проверяют её запуском с **JFR** (`Java Flight Recorder`) и дампом потоков, а не чтением исходников библиотеки.

## Оглавление

- [1. Попадёт ли native frame на ваш стек, если его вызывает библиотека](#1-попадёт-ли-native-frame-на-ваш-стек-если-его-вызывает-библиотека)
- [2. Когда библиотека не закрепляет ваш поток](#2-когда-библиотека-не-закрепляет-ваш-поток)
- [3. Насколько проблема актуальна на практике](#3-насколько-проблема-актуальна-на-практике)
- [4. Как проверить pinning через JFR](#4-как-проверить-pinning-через-jfr)
- [5. Что делать, если библиотека закрепляет поток](#5-что-делать-если-библиотека-закрепляет-поток)

---

## 1. Попадёт ли native frame на ваш стек, если его вызывает библиотека

Да, попадёт. Пока этот кадр лежит на стеке, **unmount** не произойдёт.

Код библиотеки не выполняется в каком-то своём отдельном потоке. Когда ваш метод `report.build()` вызывает `pdf.render()`, метод библиотеки выполняется на вашем же виртуальном потоке. Каждый вложенный вызов ложится новым кадром поверх одного и того же **call stack**:

1. Снизу лежат кадры вашего кода.
2. Поверх них ложатся Java-кадры методов библиотеки.
3. Когда код библиотеки на любой глубине вызывает метод с модификатором `native`, JVM кладёт **native frame** на вершину того же **call stack**.

> **native frame** — кадр вызова функции на C или C++. JVM не знает, как устроен такой кадр, поэтому не может скопировать его в **Java heap** и потом восстановить.

Для JVM не важно, вызвали вы `native`-метод сами или через десять слоёв чужой библиотеки. Пока **native frame** лежит на стеке, JVM не может скопировать стек в **Java heap** и сделать **unmount**. Если C-код в этот момент ждёт сеть, диск или блокировку операционной системы, ваш виртуальный поток держит **carrier**. Это **pinning**.

![Ваш код одинаковый, разница внутри библиотеки](images/03-library-native-3d.png)

Что показывает рисунок:

1. Зелёный кадр — ваш метод `report.build()`. Он одинаковый на обеих половинах.
2. Слева библиотека A написана целиком на Java. Пока она ждёт диск, на стеке только Java-кадры. JVM копирует стек в **Java heap**, и `worker-1` уходит обслуживать другие запросы.
3. Справа библиотека B вызывает свой метод `native renderC()`, и на вершине стека появляется оранжевый кадр C-кода. Если C-код ждёт диск, JVM не может скопировать стек, и `worker-1` стоит.
4. **pinning** длится, только пока `native`-метод не вернул управление. После возврата JVM снимает **native frame** со стека, и **unmount** снова возможен.

---

## 2. Когда библиотека не закрепляет ваш поток

Ваш виртуальный поток сделает **unmount** и при библиотеке с C-кодом, если C-код ждёт не на вашем стеке. Так бывает, когда библиотека сама отдаёт C-код своему **thread pool** платформенных потоков. Ваш поток в это время ждёт результат обычным Java-методом, например `Future.get()` или `CompletableFuture.join()`.

![Когда библиотека не закрепляет ваш поток](images/03-library-pool-3d.png)

Что показывает рисунок:

1. Ваш виртуальный поток вызывает `pdf.render()`. Библиотека передаёт задачу через `submit(task)` своему платформенному потоку `pdf-native-1`.
2. На платформенном потоке выполняется `native renderC()`, и C-код ждёт диск. Платформенный поток просто заблокирован. **Carrier** он не держит, потому что сам является потоком операционной системы.
3. Ваш виртуальный поток ждёт в `future.get()`. Это Java-метод, поэтому на вашем стеке только Java-кадры, и JVM делает **unmount**.

Второй безопасный случай — `native`-метод ничего не ждёт, а быстро считает в памяти и возвращается. Поток, который считает, и так занимает **carrier**, и в обычном Java-коде тоже. Поэтому **unmount** здесь не нужен, и **pinning** не мешает.

---

## 3. Насколько проблема актуальна на практике

В обычном бизнес-коде проблема встречается редко, но она реальна.

Напрямую `native`-методы в Java почти никто не пишет. Однако сторонние библиотеки с кодом на C или C++ в проектах встречаются. Например:

- криптография и электронная подпись через нативные провайдеры: PKCS#11, OpenSSL;
- обработка изображений, видео и распознавание текста: OpenCV, Tesseract;
- встраиваемые хранилища и кодеки через Java Native Interface: RocksDB, SQLite, Zstd.

Сам вызов `native`-метода ещё не проблема. Опасность возникает, только когда совпадают два условия:

1. На стеке виртуального потока лежит **native frame**.
2. Внутри этого вызова поток долго ждёт ввода-вывода или внешней блокировки.

В стандартном Spring-сервисе с HTTP, PostgreSQL, Redis и Kafka клиенты написаны на Java, поэтому **pinning** из-за `native` почти не встречается. С JDK 24 `synchronized` больше не закрепляет виртуальный поток. Поэтому главными редкими исключениями остались **native frame** и ожидание внутри инициализации класса.

---

## 4. Как проверить pinning через JFR

Исходники библиотеки читать не нужно. Достаточно запустить код с записью **JFR** (`Java Flight Recorder`) и посмотреть событие `jdk.VirtualThreadPinned`.

> **JFR** (`Java Flight Recorder`) — журнал событий, встроенный в JVM. Событие `jdk.VirtualThreadPinned` JVM пишет, когда виртуальный поток пытается ждать (**park**), но не может сделать **unmount** и держит **carrier** дольше порога. Стек события показывает и ваш метод, и метод библиотеки, на котором поток застрял.

По умолчанию порог события — 20 мс. Для проверки порог лучше снизить: до `0ms`, чтобы увидеть все закрепления, или до `10ms`, чтобы отсечь шум короче миллисекунды.

Событие видит не всё. Если C-код ждёт сам, без вызова Java-кода, события нет, и закрепление ищут по сэмплам native-методов и дампу потоков (раздел 4.4).

### 4.1. Шаги

Шаги ниже проходят на сервисе `pinning-lab` из этого курса. Он лежит в папке `virtual-threads-study\pinning-lab` и печатает PDF разными «библиотеками». Для своего сервиса шаги те же: другой только способ запуска.

1. Запустите `pinning-lab` с записью **JFR** (`Java Flight Recorder`). Свойство `-Pjfr` добавляет к JVM флаг `-XX:StartFlightRecording` из `pinning-lab/build.gradle`. Gradle берёт JDK 27 из toolchain.

   ```bash

   cd D:\Project_infra\greeting-service-infra\virtual-threads-study
   .\gradlew.bat :pinning-lab:bootRun -Pjfr
   ```

   Флаг, который добавляет `-Pjfr`:

   ```text
   -XX:StartFlightRecording:filename=build/pin.jfr,dumponexit=true,jdk.VirtualThreadPinned#threshold=10ms
   ```

   - `filename=build/pin.jfr` — куда сохранить запись, путь от папки `pinning-lab`;
   - `dumponexit=true` — записать файл при остановке JVM;
   - `jdk.VirtualThreadPinned#threshold=10ms` — записывать закрепления дольше 10 мс, а не только дольше 20 мс по умолчанию. При `0ms` в Spring-сервисе в сводку попадают десятки закреплений короче миллисекунды: их дают Jackson и `HttpClient`, когда впервые инициализируют свои классы.

2. Дождитесь строки `Started PinningLabApplication`. Во втором терминале отправьте 20 одновременных запросов на печать PDF библиотекой, которая из C-кода вызывает Java-код:

   ```bash

   curl "http://127.0.0.1:8091/lab/load/native-callback?requests=20"
   ```

3. Остановите приложение в первом терминале (`Ctrl+C`). JVM сохранит `pinning-lab\build\pin.jfr`.

4. Посмотрите сводку: какой метод закреплял поток, сколько раз и как долго.

   ```bash

   cd D:\Project_infra\greeting-service-infra\virtual-threads-study\pinning-lab\build
   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" view pinned-threads pin.jfr
   ```

5. Если сводка не пустая, напечатайте события с полным стеком. По умолчанию `jfr print` показывает только 5 верхних кадров, а метод библиотеки обычно лежит глубже. Поэтому глубину нужно увеличить. Команду запускайте из той же папки `pinning-lab\build`:

   ```bash

   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.VirtualThreadPinned --stack-depth 64 pin.jfr
   ```

6. В стеке события найдите первый кадр с пакетом библиотеки, а ниже него — ваш метод. Это место, где библиотека держит **carrier**.

Пустая сводка в шаге 4 ещё не доказывает, что **pinning** нет. Если C-код ждёт сам, событие не появляется (раздел 4.4).

### 4.2. Как передать флаг в Spring Boot и IntelliJ IDEA

- **Gradle `bootRun`** — в `build.gradle`:

  ```groovy
  bootRun {
      jvmArgs = ["-XX:StartFlightRecording:filename=pin.jfr,dumponexit=true,jdk.VirtualThreadPinned#threshold=0ms"]
  }
  ```

- **IntelliJ IDEA** — в конфигурации запуска, поле **VM options**: `-XX:StartFlightRecording:filename=pin.jfr,dumponexit=true,jdk.VirtualThreadPinned#threshold=0ms`.

### 4.3. Как выглядит результат

Команды проверены на JDK 27.0.1.1. В примере виртуальный поток ждёт 300 мс внутри `static`-блока класса `Tariffs`.

Сводка `jfr view pinned-threads`:

```text
                             Pinned Virtual Threads

Method                           Pinned Count Longest Pinning Total Time Pinned
-------------------------------- ------------ --------------- -----------------
PinCheck$Tariffs.<clinit>()                 2          299 ms            301 ms
```

Одно событие из `jfr print --stack-depth 64`:

```text
jdk.VirtualThreadPinned {
  duration = 299 ms
  blockingOperation = "LockSupport.park"
  pinnedReason = "VM call to PinCheck$Tariffs.<clinit> on stack"
  carrierThread = "ForkJoinPool-1-worker-1" (javaThreadId = 40)
  eventThread = "" (javaThreadId = 39, virtual)
  stackTrace = [
    java.lang.VirtualThread.parkOnCarrierThread(boolean, long) line: 853
    ...
    java.lang.Thread.sleep(long) line: 593
    PinCheck$Tariffs.<clinit>() line: 11
    PinCheck.lambda$main$0() line: 21
    ...
  ]
}
```

Как читать событие:

1. `duration` — сколько времени поток держал **carrier**: 299 мс.
2. `blockingOperation` — на какой операции поток ждал: `LockSupport.park`, то есть `Thread.sleep`.
3. `pinnedReason` — почему **unmount** не получился. Здесь на стеке лежит кадр JVM, который выполняет `static`-блок. Если C-код библиотеки вызвал Java callback, и тот ждёт, в поле будет `Native or VM frame on stack`.
4. `carrierThread` — какой **carrier** простаивал: `ForkJoinPool-1-worker-1`.
5. `stackTrace` — путь от ожидания вниз до вашего кода. Над вашим методом лежит метод, который закрепил поток.

### 4.4. Когда событие `jdk.VirtualThreadPinned` не появляется

Событие появляется, только когда виртуальный поток пытается сделать **park**. Поэтому из двух вариантов библиотеки с C-кодом **JFR** (`Java Flight Recorder`) показывает событием только один. Оба варианта проверены запуском на JDK 27.0.1.1 в [практике](03-locks-pinning-additional-tasks.md):

| Что делает C-код библиотеки | Событие `jdk.VirtualThreadPinned` | **carrier** |
|---|---|---|
| Вызывает Java callback, а тот ждёт через `Thread.sleep` или сокет | есть, `pinnedReason = "Native or VM frame on stack"` | занят |
| Сам ждёт системным вызовом, например `Sleep` или `read` | **нет**: Java-код не выполняется, попытки **park** нет | занят |

Во втором случае закрепление ищут двумя другими способами.

1. **Сэмплы native-методов в той же записи JFR (`Java Flight Recorder`).** Событие `jdk.NativeMethodSample` Java Flight Recorder по умолчанию пишет раз в 20 мс для каждого потока, который выполняет native-код. Виртуальный поток помечен словом `virtual`, а в стеке виден метод библиотеки:

   ```bash

   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.NativeMethodSample --stack-depth 8 pin.jfr | findstr /C:"virtual)"
   ```

2. **Дамп потоков во время нагрузки.** У виртуального потока, который держит **carrier**, в дампе `"state": "RUNNABLE"` и заполнено поле `"carrier"`, а верхний кадр — метод библиотеки:

   ```bash

   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jcmd" <pid> Thread.dump_to_file -format=json threads.json
   ```

Признак такого случая со стороны сервиса: лёгкие запросы отвечают медленно, процессор почти свободен, а сводка `jfr view pinned-threads` пустая.

### 4.5. Почему планировщик не добавляет carrier при pinning и как это увидеть

Планировщик не видит, что **carrier** закреплён **native frame**. Поэтому замену закреплённому **carrier** он не запускает, даже если до предела `jdk.virtualThreadScheduler.maxPoolSize` (по умолчанию 256) ещё далеко.

Новый **carrier** запускается только из кода самой JDK. Перед операцией, которая надолго займёт поток операционной системы, метод JDK вызывает внутренний метод `Blocker.begin()`. В Spring Boot это не вызов из `@Service`, а ожидание снаружи: ответ DNS (Domain Name System) при подключении по имени хоста, внешняя программа, сброс файла на диск. Полный список ситуаций — в теме 03, раздел 2. `Blocker.begin()` просит у `ForkJoinPool` планировщика запасной поток, и `ForkJoinPool` запускает новый **carrier**.

Ваш C-код или C-код библиотеки `Blocker.begin()` не вызывает. Поэтому на нём число **carrier** не растёт.

Опыт в `pinning-lab` на двух **carrier**, по 20 одновременных запросов на печать PDF, JDK 27.0.1.1:

| Библиотека | Что ждёт 200 мс | **carrier** до → во время | `/ping`, худший |
|---|---|---|---|
| `native-blocking` | C-функция `Sleep` | 3 → 3 | 1881 мс |
| `sync-write` | `RandomAccessFile.write`, файл `"rws"` | 3 → 22 | 49 мс |

До нагрузки **carrier** уже 3, а не 2. Третий **carrier** планировщик запустил при первом запросе: logback писал строку лога в `System.out`, а эта запись тоже вызывает `Blocker.begin()`.

Число **carrier** видно двумя способами.

1. **JFR (`Java Flight Recorder`), событие `jdk.ThreadStart`.** JVM пишет это событие при запуске каждого платформенного потока, и запись по умолчанию его включает. Новый **carrier** называется `ForkJoinPool-1-worker-N`. В стеке события видно, какой метод попросил запасной поток:

   ```bash

   "C:\Users\sky\.jdks\openjdk-27.0.1.1\bin\jfr" print --events jdk.ThreadStart --stack-depth 20 pin.jfr
   ```

   ```text
   jdk.ThreadStart {
     thread = "ForkJoinPool-1-worker-4"
     parentThread = "ForkJoinPool-1-worker-1"
     stackTrace = [
       java.util.concurrent.ForkJoinPool.createWorker() line: 1754
       java.util.concurrent.ForkJoinPool.tryCompensate(long) line: 2216
       ...
       jdk.internal.misc.Blocker.begin() line: 70
       jdk.internal.misc.Blocker.begin(boolean) line: 81
       java.io.RandomAccessFile.implWriteBytes(byte[], int, int) line: 600
       ...
       com.example.pinninglab.thirdparty.pdf.SyncWritePdfEngine.render(String) line: 34
       com.example.pinninglab.report.ReportController.direct(String, String) line: 44
     ]
   }
   ```

   Стек читается снизу вверх:

   1. `ReportController.direct` — ваш код. Он вызвал библиотеку `SyncWritePdfEngine`.
   2. Библиотека вызвала `RandomAccessFile.write`, и метод JDK перед записью вызвал `Blocker.begin()`.
   3. `ForkJoinPool.tryCompensate` решил, что нужен запасной поток, и `createWorker` запустил `ForkJoinPool-1-worker-4`.

   При нагрузке `native-blocking` событий `jdk.ThreadStart` со стеком `NativeBlockingPdfEngine` нет ни одного. Для JDK этот вызов C-кода выглядит как обычная работа процессора.

2. **Дамп потоков или счётчик.** В `jcmd <pid> Thread.print` посчитайте потоки с именем `ForkJoinPool-1-worker-`. В `pinning-lab` то же число показывают `GET /lab/carriers` и поле `carriersMax` в ответе `/lab/load`.

Запасной **carrier** живёт после нагрузки ещё около 30 секунд, потом `ForkJoinPool` его останавливает. Поэтому опыт с `native-blocking` запускайте первым или после паузы.

Практика — [задача 03.9](03-locks-pinning-additional-tasks.md#задача-039-добавит-ли-планировщик-carrier).

---

## 5. Что делать, если библиотека закрепляет поток

1. Поищите версию библиотеки на чистой Java или вариант без нативной части.
2. Если замены нет, выполняйте вызовы этой библиотеки в отдельном небольшом **thread pool** платформенных потоков, например `Executors.newFixedThreadPool(8)`. Виртуальный поток ждёт результат в `future.get()` и делает **unmount**, как на рисунке раздела 2.
3. Если вызовы короткие, но их много одновременно, ограничьте число одновременных вызовов через `Semaphore`, чтобы закреплённые потоки не заняли все **carrier**.

После исправления повторите шаги раздела 4: сводка `jfr view pinned-threads` для этой библиотеки должна стать пустой.
