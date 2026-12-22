# Просмотр pinning в Java JFR Profiler

Запись даёт тест `T03PayTest.manyAccounts` у класса `T03PaymentService`. Виртуальные потоки в тесте называются `pay-1` … `pay-200`. Плагин Java JFR Profiler показывает эти имена как треки.

Файл: `virtual-threads-study/build/pinned-events.jfr`. Копия рядом с классом: `virtual-threads-study/src/main/java/com/example/vtcourse/t03/payments/service/pinned-events.jfr`.

Если вкладка `.jfr` уже открыта со старой записью, закройте её и откройте файл заново. Если слева по-прежнему пять треков без `pay-`, перезапустите IDEA и снова откройте этот `.jfr`.

## Как открыть запись класса

1. Запустите тест `T03PayTest` (оба метода или только `manyAccounts`).
2. В дереве проекта откройте `pinned-events.jfr` рядом с `T03PaymentService.java`, либо файл в `virtual-threads-study/build`.
3. В списке треков слева в поле **Enter filter terms** введите `pay`.
4. Нажмите трек `pay-1`.
5. Внизу откройте вкладку **Marker Table**.

## Что видно на треке `pay-*`

У платежа три маркера:

- `jdk.VirtualThreadStart` — виртуальный поток с этим именем создан.
- `jdk.ThreadSleep` — ожидание 100 мс внутри `PaymentLedger.record`, его вызывает `T03PaymentService.pay`.
- `jdk.VirtualThreadEnd` — поток закончил задачу.

Так выглядит штатная работа `pay`: проверка и списание под `synchronized` на счёте, запись в таблицу операций через `Thread.sleep(100)`, **carrier** при этом не закреплён.

## Если появилось закрепление

На том же треке в **Marker Table** будет строка `jdk.VirtualThreadPinned`.

Поля этой строки:

- `duration` — сколько виртуальный поток держал **carrier**.
- `blockingOperation` — на какой операции остановился, например `Contended monitor enter`.
- `pinnedReason` — почему не вышел **unmount**, например `Freeze or preempt failed (2)`.

Фильтр **Filter Markers** над таблицей ищет по имени маркера. Строка `VirtualThreadPinned` оставляет только закрепление.

Разбор этих полей на примере холодного запуска — в [03-locks-pinning-errors.md](../../virtual-threads-study/docs/virtual-threads-course/03-locks-pinning-errors.md).
