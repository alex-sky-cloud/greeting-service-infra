# Шаг 10. Context ready

Прочитайте теорию в конспекте «Жизненный цикл bean в Spring + только Spring», шаг 10. Затем выполните практическое задание в этом файле.

Это событие всего **ApplicationContext**, а не шаг жизненного цикла одного **bean**. Оно наступает один раз, когда созданы все singleton без отложенной инициализации.

Порядок после шагов 4–9 у всех **bean**:

1. `SmartInitializingSingleton.afterSingletonsInstantiated()` — Spring вызывает его сам, один раз у каждого **bean**, который реализует этот интерфейс.
2. `ContextRefreshedEvent`.
3. `ApplicationReadyEvent` в Spring Boot.

К этому моменту **proxy** уже в карте **bean**. Вызов бизнес-метода с `@Transactional` через **proxy** открывает транзакцию. Вызов `this.method()` внутри исходного объекта по-прежнему обходит **proxy**.

В проекте строка `[lifecycle] contextReady` пишется на `ApplicationReadyEvent`. Запросы трёх клиентов идут уже на **virtual**-потоках. Колбэки старта **bean** были на **platform**.

## Задание

Обычный запуск: [как запускать](README.md).

1. Найдите `[lifecycle] contextReady  bean=applicationContext`.
2. Найдите блок `[demo]` с ответами `user-1`, `user-2`, `user-3`.
3. В JFR найдите `VIRTUAL  start` и события `TX` с `virtual`.

## Что должно быть видно

  - `contextReady` идёт после `postProcessAfterInitialization` прикладных **bean**.
  - Запросы клиентов идут уже на **virtual**-потоках, а **callback** старта были на **platform**.
  - У `TX methodEnter` на запросе `txActive=true`.

Дополнительно по конспекту.

1. Найдите `[lifecycle] applicationReady  bean=cacheWarmupListener`.
2. Рядом найдите `[lifecycle] loadActiveTariffsToCache  bean=tariffService`.

Что должно быть видно.

  - Прогрев кэша идёт после шага 9, вызов `TariffService` проходит через **proxy**.
