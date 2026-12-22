# Установка и настройка Java JFR Profiler

Плагин [Java JFR Profiler](https://plugins.jetbrains.com/plugin/20937-java-jfr-profiler) открывает файл `.jfr` внутри IntelliJ IDEA: шкала времени, стеки, маркеры событий. Встроенный **Profiler** IDEA для этого не подходит. Он ждёт снимок CPU-сэмплов и на записи теста с `jdk.VirtualThreadPinned` пишет `Cannot import the profiler dump: java.lang.IllegalArgumentException: Failed requirement.`

Этот документ — установка и настройка плагина на двух ветках IDEA: **2024.3** (сборка `243`) и **2025.3** и новее (сборка `253`). Пример записи — тест `T03PayTest.manyAccounts` в `virtual-threads-study`. Как в просмотрщике найти поля `duration`, `blockingOperation` и `pinnedReason` — в соседнем файле [Просмотр pinning в Java JFR Profiler.md](Просмотр%20pinning%20в%20Java%20JFR%20Profiler.md).

## Оглавление

- [Чем плагин отличается от Profiler и от JMC](#чем-плагин-отличается-от-profiler-и-от-jmc)
- [Какая у вас IDEA](#какая-у-вас-idea)
- [Старая IDEA 2024.3, сборка 243](#старая-idea-20243-сборка-243)
- [Новая IDEA 2025.3 и новее, сборка 253](#новая-idea-20253-и-новее-сборка-253)
- [Firefox Profiler — это не браузер Firefox](#firefox-profiler--это-не-браузер-firefox)
- [Какой файл открывать и зачем в нём шаблон default](#какой-файл-открывать-и-зачем-в-нём-шаблон-default)
- [Как получить запись](#как-получить-запись)
- [Как открыть запись в плагине](#как-открыть-запись-в-плагине)
- [Ошибки и что они значат](#ошибки-и-что-они-значат)

---

## Чем плагин отличается от Profiler и от JMC

Встроенный **Profiler** IntelliJ (**View → Tool Windows → Profiler**, кнопка **Open Snapshot**) строит flame graph из CPU-сэмплов. Файл теста с закреплением виртуальных потоков он отвергает.

Плагин **Java JFR Profiler** конвертирует `.jfr` во встроенный просмотрщик **Firefox Profiler** (в новых версиях ещё **Jeffrey**). События видны на шкале времени.

**Java Mission Control** (**JMC**) — отдельная программа. Таблицу полей `duration`, `blockingOperation`, `pinnedReason` и стек удобнее смотреть там, на странице **Event Browser**. Плагин это не заменяет. Локальное руководство: `docs/profiler/Java Mission Control`.

---

## Какая у вас IDEA

**Help → About**. Нужна строка **Build**. Префикс `IU-` — Ultimate.

| Сборка в About | Версия IDEA | Какой плагин ставить |
|---|---|---|
| `IU-243.21565.193` и любая `243.*` | **2024.3** | только **0.0.17** |
| `251.*` | **2025.1** | **0.0.18** … **0.0.20** |
| `252.*` | **2025.2** | **0.0.24** … **0.0.26** |
| `253.*` и новее | **2025.3** и дальше | **0.0.27** с GitHub, сборка `-full`, если нужен **Jeffrey** |

Сайт Marketplace в браузере всегда отдаёт последнюю версию. Последняя **0.0.27** требует сборку **253**. На IDEA **2024.3** она пишет: `requires build 253 or newer but the current build is IU-243…`. Ставить нужно из Marketplace **внутри этой IDEA** или ZIP конкретной версии с GitHub.

Страница версий: https://plugins.jetbrains.com/plugin/20937-java-jfr-profiler/versions

---

## Старая IDEA 2024.3, сборка 243

### Из Marketplace внутри этой IDEA

1. **Settings → Plugins → Marketplace**.
2. Поиск: `Java JFR Profiler`.
3. **Install**. Среда сама возьмёт версию, совместимую с `243`, это **0.0.17**.
4. Перезапуск IDEA.

Не качайте Latest с сайта в браузере и не ставьте его через **Install Plugin from Disk**. Latest — это **0.0.27**.

### С диска, если Marketplace недоступен

Нужен релиз **v0.0.17**, не Latest:

https://github.com/parttimenerd/intellij-profiler-plugin/releases/tag/v0.0.17

Файл `intellij-profiler-plugin.zip`. Затем **Settings → Plugins → шестерёнка → Install Plugin from Disk**.

В **0.0.17** нет просмотрщика **Jeffrey**. Он появился в **0.0.18**, а та уже требует IDEA **2025.1**. На 2024.3 остаётся только **Firefox Profiler**.

Конвертер **0.0.17** падает на записи, где нет времени старта и CPU-сэмплов. Поэтому запись теста обязана использовать шаблон **JFR** `default`. Это сделано в классе `PinnedEvents`. Без шаблона плагин отвечает `500` и в консоли вкладки пишет `Could not find start time`.

---

## Новая IDEA 2025.3 и новее, сборка 253

1. **Settings → Plugins → Marketplace**, поиск `Java JFR Profiler`, **Install**.
2. Либо ZIP **0.0.27** с https://github.com/parttimenerd/intellij-profiler-plugin/releases/tag/v0.0.27
3. Если нужен **Jeffrey**, берите `-full.zip`, не `-slim.zip`. **Jeffrey** запускается на первом **JDK 25+** в системе. Путь к Java указывать не нужно, если стоит `openjdk-27.0.1.1`.
4. В вкладке `.jfr` на панели редактора переключите выпадающий список с **Firefox Profiler** на **Jeffrey**, либо правый щелчок по файлу → **Open with Jeffrey**.

Чтобы **Jeffrey** открывался сразу, в корне проекта IntelliJ файл `.profileconfig.json`:

```json
{
  "defaultViewer": "JEFFREY"
}
```

Значения поля `defaultViewer`: `FIREFOX_PROFILER` или `JEFFREY`. Это настройка плагина, не путь к браузеру.

---

## Firefox Profiler — это не браузер Firefox

**Firefox Profiler** — имя встроенного просмотрщика. Плагин рисует его внутри IDEA через **JCEF** (встроенный Chromium). Браузер Mozilla не нужен. В настройках IDEA нет поля «путь к Firefox» для этого плагина.

Кнопка **Back to home** внутри ошибки уводит на публичный сайт profiler.firefox.com. Это уже не ваш `.jfr`. Закройте вкладку и откройте файл заново из дерева проекта.

---

## Какой файл открывать и зачем в нём шаблон default

Класс `virtual-threads-study/src/test/java/com/example/vtcourse/common/PinnedEvents.java` пишет запись, пока идёт действие теста.

Он берёт шаблон **JFR** `default` через `Configuration.getConfiguration("default")` и отдельно включает событие `jdk.VirtualThreadPinned` с порогом `0`. Тесту в список возвращаются только события закрепления. В файл на диск попадает полная запись шаблона.

Шаблон `default` нужен плагину, не тесту. Конвертер **0.0.17** ищет в файле время старта записи (`jdk.ActiveRecording`) и сэмплы (`jdk.ExecutionSample`, `jdk.NativeMethodSample`). Запись только из `jdk.VirtualThreadPinned` этих полей не содержит. Тогда плагин отвечает `500` и пишет `Could not find start time`.

Канонический файл после прогона:

`D:\Project_infra\greeting-service-infra\virtual-threads-study\build\pinned-events.jfr`

Класс копирует тот же файл ещё сюда, если тест запущен с другим рабочим каталогом (так IntelliJ открывает исходник сервиса):

`D:\Project_infra\greeting-service-infra\virtual-threads-study\src\main\java\com\example\vtcourse\t03\payments\service\pinned-events.jfr`

Открывайте любой из двух после нового прогона. Старый файл на диске плагин мог закэшировать: вкладку закройте и откройте файл снова.

---

## Как получить запись

Нужен один метод `manyAccounts`, не весь класс `T03PayTest`. Первый тест загружает класс `Slow`, и короткого **pinning** при загрузке может не быть.

В IntelliJ: зелёная стрелка слева от метода `manyAccounts` в `T03PayTest.java`.

В **Git Bash**. Путь диска `D:` здесь `/d/`, не `/mnt/d`:

```bash

cd /d/Project_infra/greeting-service-infra/virtual-threads-study
./gradlew test --tests "com.example.vtcourse.t03.payments.T03PayTest.manyAccounts"
```

Тест на холодном запуске может быть красным: в записи есть `jdk.VirtualThreadPinned`. Для просмотра в плагине это нормально. Файл `.jfr` уже лежит в `build/pinned-events.jfr`.

Проверить, что в файле есть старт записи:

```bash

cd /d/Project_infra/greeting-service-infra/virtual-threads-study
"/c/Users/sky/.jdks/openjdk-27.0.1.1/bin/jfr" summary build/pinned-events.jfr
```

В сводке должны быть строки `Start:`, `jdk.ActiveRecording` и `jdk.VirtualThreadPinned`. Тогда плагин **0.0.17** может сконвертировать файл.

Печать только закрепления со стеком:

```bash

cd /d/Project_infra/greeting-service-infra/virtual-threads-study
"/c/Users/sky/.jdks/openjdk-27.0.1.1/bin/jfr" print --events jdk.VirtualThreadPinned --stack-depth 12 build/pinned-events.jfr
```

Разбор полей этой печати — в `virtual-threads-study/docs/virtual-threads-course/03-locks-pinning-errors.md`. Как те же поля найти в просмотрщике — в [Просмотр pinning в Java JFR Profiler.md](Просмотр%20pinning%20в%20Java%20JFR%20Profiler.md).

---

## Как открыть запись в плагине

1. Не используйте **Profiler → Open Snapshot**.
2. В дереве проекта найдите `pinned-events.jfr` и откройте двойным щелчком. Либо **File → Open** и укажите `virtual-threads-study/build/pinned-events.jfr`.
3. Если вкладка уже была открыта до нового прогона — закройте её и откройте файл снова.
4. На IDEA **2025.3** при необходимости переключите просмотрщик на **Jeffrey**.

---

## Ошибки и что они значат

| Что на экране | Что это | Что сделать |
|---|---|---|
| `requires build 253 or newer but the current build is IU-243…` | Поставили **0.0.27** на IDEA **2024.3** | Ставить **0.0.17** из Marketplace этой IDEA или ZIP `v0.0.17` |
| `Cannot import the profiler dump: Failed requirement.` | Открыли файл встроенным **Profiler** | Открыть `.jfr` из дерева проекта плагином, не **Open Snapshot** |
| `Could not fetch the profile… 500` и в `err_*.txt`: `Could not find start time` | Запись без шаблона `default`, конвертер **0.0.17** не нашёл старт | Прогнать тест после правки `PinnedEvents`, закрыть вкладку, открыть новый файл |
| **Back to home** внутри вкладки | Публичный сайт Firefox Profiler | Закрыть вкладку, не ходить на сайт |
| Нет пункта **Jeffrey** | IDEA **2024.3** или ZIP `-slim` | На 2024.3 **Jeffrey** нет. На 2025.3 ставить `-full.zip` |
